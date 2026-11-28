package com.happyfamily.jichulnote.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AnalysisScreen(vm: MainVm) {
    val m = vm.month
    val d = load(m) { Stats.month(m) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
        ScreenHeader("분석") { MonthChip(vm) }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (d == null) return@Column
            Card(pad = 20.dp) {
                if (d.byCat.isEmpty()) {
                    Text("이 달 지출 기록이 없어요", color = C.mute, fontSize = 15.sp, modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    val top = d.byCat.take(4) + (if (d.byCat.size > 4) listOf("기타" to d.byCat.drop(4).sumOf { it.second }) else emptyList())
                    val total = top.sumOf { it.second }.coerceAtLeast(1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                var start = -90f
                                val sw = size.minDimension * 0.17f
                                top.forEachIndexed { i, (_, v) ->
                                    val sweep = 360f * v / total
                                    drawArc(chartColors[i % chartColors.size], start, sweep - 1.2f, false, topLeft = Offset(sw / 2, sw / 2),
                                        size = Size(size.width - sw, size.height - sw), style = Stroke(sw))
                                    start += sweep
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("총 지출", fontSize = 13.sp, color = C.sub)
                                Text(short(d.spend), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(18.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            top.forEachIndexed { i, (c, v) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(chartColors[i % chartColors.size]))
                                    Spacer(Modifier.width(8.dp))
                                    Text(c, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(num(v), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            Card(pad = 20.dp) {
                val days = d.daily.size
                val avgBase = if (d.todayIndex >= 0) d.todayIndex + 1 else days
                val avg = d.daily.take(avgBase).sum() / avgBase.coerceAtLeast(1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("일별 지출", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("평균 ${won(avg)}", fontSize = 14.sp, color = C.sub)
                }
                Spacer(Modifier.height(14.dp))
                val max = (d.daily.maxOrNull() ?: 0).coerceAtLeast(1)
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val gap = size.width / days
                    val bw = gap * 0.62f
                    val ay = size.height - size.height * (avg.toFloat() / max)
                    drawLine(Color(0xFFBFD8C8), Offset(0f, ay), Offset(size.width, ay), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    d.daily.forEachIndexed { i, v ->
                        val h = (size.height * v / max).coerceAtLeast(if (v > 0) 6f else 3f)
                        val x = i * gap + (gap - bw) / 2
                        val color = when {
                            i == d.todayIndex -> Color(0xFF17804C)
                            d.todayIndex in 0 until i -> Color(0xFFEDF3EF)
                            else -> Color(0xFFB9E6CB)
                        }
                        drawRoundRect(color, Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 3))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    Text("1일", fontSize = 13.sp, color = C.mute)
                    Spacer(Modifier.weight(1f)); Text("15일", fontSize = 13.sp, color = C.mute); Spacer(Modifier.weight(1f))
                    Text("${days}일", fontSize = 13.sp, color = C.mute)
                }
            }
            if (d.top.isNotEmpty()) Card(pad = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.EmojiEvents, null, tint = C.amber)
                    Spacer(Modifier.width(8.dp))
                    Text("많이 쓴 곳 TOP 3", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("횟수 · 금액", fontSize = 14.sp, color = C.sub)
                }
                Spacer(Modifier.height(6.dp))
                d.top.forEachIndexed { i, (name, cnt, amt) ->
                    if (i > 0) Divider()
                    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(C.greenSoft), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", fontWeight = FontWeight.Bold, color = C.greenDark, fontSize = 16.sp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(name, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${cnt}회", fontSize = 15.sp, color = C.sub)
                        Spacer(Modifier.width(14.dp))
                        Text(num(amt), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            d.insight?.let { (a, b) ->
                val up = a.contains("늘었") || a.contains("더 썼")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.horizontalGradient(listOf(Color(0xFFFFF9E6), Color(0xFFEAF7EE))))
                        .padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Lightbulb, null, tint = C.amber, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Text(b, fontSize = 14.sp, color = C.sub)
                    }
                    Icon(if (up) Icons.Outlined.TrendingUp else Icons.Outlined.TrendingDown, null, tint = C.greenLight, modifier = Modifier.size(34.dp))
                }
            }
        }
    }
}

fun short(v: Long): String = when {
    v >= 100_000_000 -> String.format("%.1f억", v / 100_000_000.0)
    v >= 10_000 -> "${v / 10_000}만"
    else -> num(v)
}
