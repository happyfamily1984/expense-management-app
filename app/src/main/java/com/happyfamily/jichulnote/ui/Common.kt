package com.happyfamily.jichulnote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happyfamily.jichulnote.data.Db
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

fun num(v: Long): String = NumberFormat.getInstance(Locale.KOREA).format(v)
fun won(v: Long): String = num(v) + "원"
fun signed(type: String, v: Long): String = (if (type == "OUT") "-" else "+") + num(v) + "원"

fun hasBatchim(w: String): Boolean { val c = w.lastOrNull() ?: return false; return c in '가'..'힣' && (c - '가') % 28 != 0 }
fun josa(w: String, a: String, b: String) = w + if (hasBatchim(w)) a else b

private val hm = SimpleDateFormat("HH:mm", Locale.KOREA)
private val md = SimpleDateFormat("M/d", Locale.KOREA)
fun timeLabel(ts: Long): String {
    val c = Calendar.getInstance(); val t = Calendar.getInstance().apply { timeInMillis = ts }
    val sameDay = c.get(Calendar.YEAR) == t.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR)
    c.add(Calendar.DAY_OF_YEAR, -1)
    val yest = c.get(Calendar.YEAR) == t.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR)
    return when { sameDay -> hm.format(ts); yest -> "어제"; else -> md.format(ts) }
}
fun hmLabel(ts: Long): String = hm.format(ts)
fun hmsLabel(ts: Long): String = SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(ts)
fun fullLabel(ts: Long): String = SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREA).format(ts)

/** DB 가 바뀔 때마다 다시 읽는다 */
@Composable
fun <T> load(vararg keys: Any?, block: () -> T): T? {
    val v by Db.version.collectAsState()
    var state by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(v, *keys) { state = withContext(Dispatchers.IO) { block() } }
    return state
}

@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = 18.dp, border: Color? = null, bg: Color = C.card, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().shadow(10.dp, shape, ambientColor = Color(0x1A1E8A57), spotColor = Color(0x1A1E8A57)).clip(shape).background(bg)
            .then(if (border != null) Modifier.border(2.dp, border, shape) else Modifier).padding(pad),
        content = content,
    )
}

@Composable
fun CatIcon(cat: String?, size: Dp = 44.dp) {
    val s = catStyle(cat)
    Box(Modifier.size(size).clip(CircleShape).background(s.bg), contentAlignment = Alignment.Center) {
        Icon(s.icon, null, tint = s.color, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun SrcTag(text: String) {
    Text(text, fontSize = 11.sp, color = C.sub, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(C.chip).padding(horizontal = 7.dp, vertical = 2.dp))
}

@Composable
fun Pill(text: String, selected: Boolean = false, color: Color = C.green, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) color else C.chip).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon?.invoke()
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else C.ink)
    }
}

@Composable
fun CatPill(cat: String, selected: Boolean, onClick: () -> Unit) {
    val s = catStyle(cat)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) C.green else s.bg).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(s.icon, null, tint = if (selected) Color.White else s.color, modifier = Modifier.size(17.dp))
        Text(cat, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else C.ink)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (enabled) C.greenDark else Color(0xFFB8C4BD)).clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, C.line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = C.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun SmallButton(text: String, color: Color = C.green, onClick: () -> Unit) {
    Text(
        text, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).border(1.5.dp, color, RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

@Composable
fun Segments(items: List<String>, selected: Int, badge: Map<Int, Int> = emptyMap(), onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFE3EEE7)).padding(4.dp)) {
        items.forEachIndexed { i, s ->
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (i == selected) Color.White else Color.Transparent).clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(s, fontSize = 14.sp, fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Medium, color = if (i == selected) C.ink else C.sub, maxLines = 1)
                val b = badge[i] ?: 0
                if (b > 0) {
                    Spacer(Modifier.width(5.dp))
                    Box(Modifier.size(19.dp).clip(CircleShape).background(C.green), contentAlignment = Alignment.Center) {
                        Text("$b", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, right: String? = null, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).clip(RoundedCornerShape(2.dp)).background(C.greenLight))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (right != null) Text("$right ›", fontSize = 14.sp, color = C.sub, modifier = if (onRight != null) Modifier.clickable(onClick = onRight) else Modifier)
    }
}

@Composable
fun TxRow(cat: String?, title: String, sub: String, tag: String?, amount: String, amountColor: Color, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatIcon(cat)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sub, fontSize = 13.sp, color = C.mute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (tag != null) { Spacer(Modifier.width(6.dp)); SrcTag(tag) }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(amount, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = amountColor)
    }
}

@Composable
fun Divider() { Box(Modifier.fillMaxWidth().height(1.dp).background(C.line)) }

@Composable
fun RawBox(text: String) {
    Text(
        text.trim(), fontSize = 13.sp, color = Color(0xFF6A5F45), lineHeight = 19.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFF8E8))
            .border(1.dp, Color(0xFFF1E2BB), RoundedCornerShape(14.dp)).padding(12.dp),
    )
}
