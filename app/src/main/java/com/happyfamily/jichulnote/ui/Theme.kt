package com.happyfamily.jichulnote.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.happyfamily.jichulnote.R

object C {
    val bgTop = Color(0xFFE6F5EB)
    val bgBottom = Color(0xFFF5FAF6)
    val card = Color.White
    val ink = Color(0xFF17211B)
    val sub = Color(0xFF5F6B65)
    val mute = Color(0xFF97A29C)
    val line = Color(0xFFEDF1EE)
    val green = Color(0xFF1E8A57)
    val greenDark = Color(0xFF136B42)
    val greenLight = Color(0xFF2FB26B)
    val greenSoft = Color(0xFFE3F4E9)
    val yellow = Color(0xFFFFC83D)
    val amber = Color(0xFFF2A93B)
    val amberSoft = Color(0xFFFFF4DC)
    val income = Color(0xFF1E9A5A)
    val red = Color(0xFFE5533D)
    val chip = Color(0xFFF1F4F2)
}

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

@Composable
fun JichulTheme(content: @Composable () -> Unit) {
    val base = TextStyle(fontFamily = Pretendard, color = C.ink)
    MaterialTheme(
        colorScheme = lightColorScheme(primary = C.green, onPrimary = Color.White, background = C.bgBottom, surface = Color.White, onSurface = C.ink, secondary = C.green),
        typography = Typography(
            bodyLarge = base.copy(fontSize = 16.sp), bodyMedium = base.copy(fontSize = 14.sp), bodySmall = base.copy(fontSize = 12.sp),
            titleLarge = base.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold), titleMedium = base.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
            labelLarge = base.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), labelMedium = base.copy(fontSize = 12.sp),
            headlineSmall = base.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
        ),
        content = content,
    )
}

/** 시안의 연한 초록 배경 + 흐릿한 원 */
@Composable
fun SoftBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.bgTop, C.bgBottom, C.bgBottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(Color(0x33A8E2BC), Color.Transparent), center = Offset(size.width * 0.95f, size.height * 0.05f), radius = size.width * 0.6f), radius = size.width * 0.6f, center = Offset(size.width * 0.95f, size.height * 0.05f))
            drawCircle(Brush.radialGradient(listOf(Color(0x26B9E8C9), Color.Transparent), center = Offset(size.width * 0.05f, size.height * 0.55f), radius = size.width * 0.5f), radius = size.width * 0.5f, center = Offset(size.width * 0.05f, size.height * 0.55f))
            drawCircle(Brush.radialGradient(listOf(Color(0x22A8E2BC), Color.Transparent), center = Offset(size.width * 0.9f, size.height * 0.92f), radius = size.width * 0.55f), radius = size.width * 0.55f, center = Offset(size.width * 0.9f, size.height * 0.92f))
        }
        content()
    }
}

data class CatStyle(val color: Color, val bg: Color, val icon: ImageVector)

fun catStyle(cat: String?): CatStyle = when (cat) {
    "식비" -> CatStyle(Color(0xFFF2643E), Color(0xFFFFEDE6), Icons.Outlined.Restaurant)
    "카페·간식" -> CatStyle(Color(0xFFB9783F), Color(0xFFF7EDE3), Icons.Outlined.LocalCafe)
    "편의점·마트" -> CatStyle(Color(0xFF2F80ED), Color(0xFFE6F0FD), Icons.Outlined.LocalGroceryStore)
    "생활" -> CatStyle(Color(0xFF14A394), Color(0xFFE1F6F3), Icons.Outlined.Home)
    "쇼핑" -> CatStyle(Color(0xFFE64C8C), Color(0xFFFCE7F0), Icons.Outlined.ShoppingBag)
    "교통" -> CatStyle(Color(0xFFF0A21B), Color(0xFFFFF3DC), Icons.Outlined.DirectionsCar)
    "주거·통신" -> CatStyle(Color(0xFF5C6BC0), Color(0xFFE9EBF8), Icons.Outlined.Wifi)
    "의료" -> CatStyle(Color(0xFF22A06B), Color(0xFFE2F5EC), Icons.Outlined.LocalHospital)
    "문화·여가" -> CatStyle(Color(0xFF8E5CF2), Color(0xFFF0E9FE), Icons.Outlined.Movie)
    "교육" -> CatStyle(Color(0xFF0EA5E9), Color(0xFFE0F4FC), Icons.Outlined.School)
    "경조·선물" -> CatStyle(Color(0xFFEC4899), Color(0xFFFCE7F3), Icons.Outlined.CardGiftcard)
    "이체" -> CatStyle(Color(0xFF7C5CE6), Color(0xFFEEE9FC), Icons.Outlined.SwapHoriz)
    "금융·보험" -> CatStyle(Color(0xFF64748B), Color(0xFFEEF1F5), Icons.Outlined.AccountBalance)
    "기타" -> CatStyle(Color(0xFF8D9893), Color(0xFFF0F2F1), Icons.Outlined.MoreHoriz)
    "급여" -> CatStyle(Color(0xFF1E9A5A), Color(0xFFE2F5EA), Icons.Outlined.Payments)
    "입금" -> CatStyle(Color(0xFF1E9A5A), Color(0xFFE2F5EA), Icons.Outlined.Savings)
    "환불" -> CatStyle(Color(0xFF1E9A5A), Color(0xFFE2F5EA), Icons.Outlined.Undo)
    else -> CatStyle(Color(0xFF8D9893), Color(0xFFF0F2F1), Icons.Outlined.HelpOutline)
}

val chartColors = listOf(Color(0xFFFF5A3C), Color(0xFF2F80ED), Color(0xFFFFC233), Color(0xFF8E5CF2), Color(0xFFC9CFCC))
