package com.kos.zss.stats.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.kos.zss.stats.R

/** SF Symbols 资源 ID 常量（与 iOS 端 Image(systemName:) 同源）。 */
object SfIcons {
    val AccountCircle = R.drawable.ic_sf_accountcircle
    val Add = R.drawable.ic_sf_add
    val AddPhotoAlternate = R.drawable.ic_sf_addphotoalternate
    val AttachMoney = R.drawable.ic_sf_attachmoney
    val CalendarToday = R.drawable.ic_sf_calendartoday
    val Campaign = R.drawable.ic_sf_campaign
    val Cancel = R.drawable.ic_sf_cancel
    val Chat = R.drawable.ic_sf_chat
    val ChatBubbleOutline = R.drawable.ic_sf_chatbubbleoutline
    val CheckCircle = R.drawable.ic_sf_checkcircle
    val ChevronRight = R.drawable.ic_sf_chevronright
    val Close = R.drawable.ic_sf_close
    val ContentCopy = R.drawable.ic_sf_contentcopy
    val CurrencyYen = R.drawable.ic_sf_currencyyen
    val DarkMode = R.drawable.ic_sf_darkmode
    val Delete = R.drawable.ic_sf_delete
    val Description = R.drawable.ic_sf_description
    val Diamond = R.drawable.ic_sf_diamond
    val DynamicFeed = R.drawable.ic_sf_dynamicfeed
    val Edit = R.drawable.ic_sf_edit
    val Email = R.drawable.ic_sf_email
    val EmojiEvents = R.drawable.ic_sf_emojievents
    val ExpandLess = R.drawable.ic_sf_expandless
    val ExpandMore = R.drawable.ic_sf_expandmore
    val Favorite = R.drawable.ic_sf_favorite
    val FavoriteBorder = R.drawable.ic_sf_favoriteborder
    val Flag = R.drawable.ic_sf_flag
    val Forum = R.drawable.ic_sf_forum
    val Groups = R.drawable.ic_sf_groups
    val HourglassEmpty = R.drawable.ic_sf_hourglassempty
    val InsertEmoticon = R.drawable.ic_sf_insertemoticon
    val Keyboard = R.drawable.ic_sf_keyboard
    val LocationOn = R.drawable.ic_sf_locationon
    val Logout = R.drawable.ic_sf_logout
    val MailOutline = R.drawable.ic_sf_mailoutline
    val Mic = R.drawable.ic_sf_mic
    val MoreVert = R.drawable.ic_sf_morevert
    val Pause = R.drawable.ic_sf_pause
    val Person = R.drawable.ic_sf_person
    val PersonAdd = R.drawable.ic_sf_personadd
    val PersonOff = R.drawable.ic_sf_personoff
    val PersonOutline = R.drawable.ic_sf_personoutline
    val Photo = R.drawable.ic_sf_photo
    val PhotoCamera = R.drawable.ic_sf_photocamera
    val PhotoLibrary = R.drawable.ic_sf_photolibrary
    val PlayArrow = R.drawable.ic_sf_playarrow
    val Refresh = R.drawable.ic_sf_refresh
    val Report = R.drawable.ic_sf_report
    val Schedule = R.drawable.ic_sf_schedule
    val Search = R.drawable.ic_sf_search
    val Settings = R.drawable.ic_sf_settings
    val ShowChart = R.drawable.ic_sf_showchart
    val SportsEsports = R.drawable.ic_sf_sportsesports
    val Star = R.drawable.ic_sf_star
    val SubdirectoryArrowRight = R.drawable.ic_sf_subdirectoryarrowright
    val VerifiedUser = R.drawable.ic_sf_verifieduser
    val Warning = R.drawable.ic_sf_warning
    val WbSunny = R.drawable.ic_sf_wbsunny
    val WifiOff = R.drawable.ic_sf_wifioff
    val ArrowBack = R.drawable.ic_sf_arrowback
}

/** 用 SF Symbol 资源绘制图标，签名与 material3 Icon 对齐，方便批量替换。 */
@Composable
fun SfIcon(
    @DrawableRes icon: Int,
    contentDescription: String? = null,
    tint: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
    )
}
