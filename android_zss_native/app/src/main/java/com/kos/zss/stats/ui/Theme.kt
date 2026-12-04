package com.kos.zss.stats.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.store.Settings
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDark
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLight

/**
 * 全局设计 token（两端统一）。
 * 单一强调色 Accent，金色仅在「皇冠 / 前三 / 邀请奖励」等游戏化语义场景保留。
 * 图表色改用同色系明度阶梯，取代原先彼此打架的莫兰迪色。
 */
object Z {
    val Blue = Color(0xFF2F6FED)      // 唯一强调色 Accent
    val Green = Color(0xFF34C759)
    val Gold = Color(0xFFE8A93C)      // 仅游戏化语义：皇冠 / 前三 / 邀请
    val Red = Color(0xFFFF453A)
    val Pink = Color(0xFFFF2D55)
    val Purple = Color(0xFFAF52DE)
    val Orange = Color(0xFFFF9F0A)
    val Teal = Color(0xFF30B0C7)
    // 图表：同色系阶梯
    val ChartBlue = Color(0xFF2F6FED)
    val ChartGreen = Color(0xFF34C759)
    val ChartGold = Color(0xFFC9922E)
    val ChartPurple = Color(0xFFAF52DE)
    val ChartPink = Color(0xFFFF2D55)
    // 表面：靠明度分层，不靠描边
    val CardLight = Color(0xFFFFFFFF)
    val BGLight = Color(0xFFF2F2F7)
    val CardAltLight = Color(0xFFE5E5EA)
    val CardDark = Color(0xFF1C1C1E)
    val BGDark = Color(0xFF000000)
    val CardAltDark = Color(0xFF2C2C2E)
}

@Composable
fun isDark(): Boolean = when (Settings.appearance) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

private val AppTypography = Typography(
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp),
    titleLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
)

/**
 * 双层主题：外层 MiuixTheme（HyperOS 交互与配色），内层 MaterialTheme（把同色映射到 M3 slot）。
 * 这样既获得 MIUIX 观感与组件能力，又让现有大量 Material3 页面无需重写即可正常显示。
 */
@Composable
fun ZSSTheme(content: @Composable () -> Unit) {
    val dark = isDark()
    val mode = when (Settings.appearance) {
        1 -> ColorSchemeMode.Light
        2 -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }
    // ThemeController 不可变，按模式重建
    val controller = remember(mode) { ThemeController(colorSchemeMode = mode) }

    MiuixTheme(controller = controller) {
        val m3 = if (dark) darkColorScheme(
            primary = Z.Blue, onPrimary = Color.White,
            secondary = Z.Teal, tertiary = Z.Purple,
            background = Z.BGDark, surface = Z.CardDark,
            surfaceVariant = Z.CardAltDark, onSurface = Color(0xFFF5F5F7),
            onSurfaceVariant = Color(0xFF98989D),
            outline = Color(0xFF38383A), error = Z.Red
        ) else lightColorScheme(
            primary = Z.Blue, onPrimary = Color.White,
            secondary = Z.Teal, tertiary = Z.Purple,
            background = Z.BGLight, surface = Z.CardLight,
            surfaceVariant = Z.CardAltLight, onSurface = Color(0xFF1C1C1E),
            onSurfaceVariant = Color(0xFF6E6E73),
            outline = Color(0xFFAEAEB2), error = Z.Red
        )
        MaterialTheme(
            colorScheme = m3,
            typography = AppTypography,
            shapes = Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(22.dp)
            ),
            content = content
        )
    }
}
