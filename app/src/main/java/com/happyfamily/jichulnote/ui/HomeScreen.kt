package com.happyfamily.jichulnote.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happyfamily.jichulnote.R
import java.time.LocalDate

@Composable
fun ScreenHeader(title: String, right: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 22.dp, end = 18.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        right?.invoke()
    }
}

@Composable
fun HomeScreen(vm: MainVm) {
    val ctx = LocalContext.current
    val d = load { Stats.home() }
    val listening = Perms.notiAccess(ctx)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
        ScreenHeader("지출노트") {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (listening) Color(0xCCE3F4E9) else C.amberSoft).clickable { vm.tab = 3 }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (listening) C.green else C.amber))
                Spacer(Modifier.width(7.dp))
                Text(if (!com.happyfamily.jichulnote.engine.Engine.full) "기본판" else if (listening) "자동 수집 중" else "알림 읽기 꺼짐", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (listening) C.greenDark else Color(0xFF9A6A12))
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Hero(d)
            if ((d?.asks ?: 0) > 0) AskBanner(d!!.asks) { vm.tab = 1; vm.histFilter = 3 }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat(Modifier.weight(1f), "오늘", d?.today ?: 0, Icons.Outlined.WbSunny, Color(0xFFFFB020), Color(0xFFEAF6EE)) { vm.tab = 1 }
                MiniStat(Modifier.weight(1f), "이번 주", d?.week ?: 0, Icons.Outlined.CalendarMonth, Color(0xFF8E5CF2), Color(0xFFF0EAFD)) { vm.tab = 2 }
            }
            Card(pad = 20.dp) {
                SectionTitle("최근 내역", "전체보기") { vm.tab = 1; vm.histFilter = 0 }
                Spacer(Modifier.height(6.dp))
                val recent = d?.recent.orEmpty()
                if (d != null && recent.isEmpty()) Text("아직 기록이 없어요. 결제 문자나 은행 앱 알림이 오면 여기에 쌓여요.", color = C.mute, fontSize = 14.sp, modifier = Modifier.padding(vertical = 18.dp))
                recent.forEachIndexed { i, t ->
                    if (i > 0) Divider()
                    TxRow(
                        t.category, t.merchant ?: "(가게 미확인)", "${timeLabel(t.ts)} · ${t.method ?: ""}", d?.sources?.get(t.id), signed(t.type, t.amount),
                        if (t.type == "OUT") C.ink else C.income,
                    ) { vm.tab = 1; vm.histFilter = 0; vm.expandedTx = t.id }
                }
            }
        }
    }
}

@Composable
private fun Hero(d: Stats.Home?) {
    val shape = RoundedCornerShape(30.dp)
    val month = LocalDate.now().monthValue
    Box(
        Modifier.fillMaxWidth().shadow(14.dp, shape, spotColor = Color(0x551E8A57)).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF27A866), Color(0xFF17804C)))),
    ) {
        Image(painterResource(R.drawable.hero_wallet), null, Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).size(width = 104.dp, height = 88.dp))
        Column(Modifier.padding(start = 24.dp, end = 20.dp, top = 22.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CalendarMonth, null, tint = Color(0xFFCBEFD9), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("${month}월 지출", color = Color(0xFFE2F6EA), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(8.dp))
            Text(won(d?.month ?: 0), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 96.dp), maxLines = 1)
            Spacer(Modifier.height(8.dp))
            if (d != null) {
                val diff = d.prevSame - d.month
                Text(buildAnnotatedString {
                    if (d.prevSame == 0L) append("지난달 같은 날 기록이 없어요")
                    else {
                        append("지난달 같은 날보다 ")
                        withStyle(SpanStyle(color = C.yellow, fontWeight = FontWeight.Bold)) { append("${won(kotlin.math.abs(diff))} ${if (diff >= 0) "덜" else "더"}") }
                        append(" 썼어요")
                    }
                }, color = Color(0xFFE8F7EE), fontSize = 15.sp)
            }
            val budget = com.happyfamily.jichulnote.engine.Engine.budget
            Spacer(Modifier.height(16.dp))
            if (budget > 0 && d != null) {
                val ratio = (d.month.toFloat() / budget).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(if (d.month > budget) Color(0xFFFF8A65) else C.yellow))
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    Text("예산 ${won(budget)}", color = Color(0xFFCBEFD9), fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("${(d.month * 100 / budget)}%", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text("설정에서 월 예산을 정하면 진행률을 보여드려요", color = Color(0xFFCBEFD9), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun AskBanner(n: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.amberSoft).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.QuestionAnswer, null, tint = C.amber, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("물어볼 것 ${n}개", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("애매한 결제는 임의로 정하지 않고 기다리고 있어요", fontSize = 13.sp, color = Color(0xFF8A6A2C))
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = C.amber)
    }
}

@Composable
private fun MiniStat(modifier: Modifier, label: String, v: Long, icon: ImageVector, tint: Color, bg: Color, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), pad = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 14.sp, color = C.sub)
                Text(won(v), fontSize = when { v >= 1_000_000 -> 14.sp; v >= 100_000 -> 16.sp; else -> 18.sp }, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}
