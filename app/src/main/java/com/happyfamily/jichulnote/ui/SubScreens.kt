package com.happyfamily.jichulnote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happyfamily.jichulnote.data.Sender
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.parse.Categories
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SubHeader(vm: MainVm, title: String, right: String? = null) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, end = 18.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "뒤로", modifier = Modifier.clip(CircleShape).clickable { vm.back() }.padding(12.dp))
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (right != null) Text(right, fontSize = 14.sp, color = C.sub)
    }
}

@Composable
fun Empty(text: String) = Text(text, color = C.mute, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(40.dp), lineHeight = 22.sp)

// ------------------------------------------------------------------ 합친 기록
@Composable
fun MergedScreen(vm: MainVm) {
    var tab by remember { mutableIntStateOf(0) }
    val lists = load { listOf(Engine.db.mergedTx("AUTO"), Engine.db.mergedTx("MANUAL"), Engine.db.mergedTx("SPLIT")) }
    Column(Modifier.fillMaxSize()) {
        SubHeader(vm, "합친 기록", lists?.let { "${it[0].size + it[1].size}건" })
        Box(Modifier.padding(horizontal = 16.dp)) {
            Segments(listOf("자동으로 합침 ${lists?.get(0)?.size ?: 0}", "내가 합침 ${lists?.get(1)?.size ?: 0}", "나눔 ${lists?.get(2)?.size ?: 0}"), tab) { tab = it }
        }
        Spacer(Modifier.height(12.dp))
        val list = lists?.get(tab).orEmpty()
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (lists != null && list.isEmpty()) item {
                Empty(if (tab == 2) "나눈 기록이 없어요" else "합친 기록이 없어요.\n문자·카드앱·은행앱에서 같은 결제가 오면 여기에 모여요.")
            }
            items(list, key = { it.id }) { t -> MergedCard(vm, t, splitView = tab == 2) }
        }
    }
}

@Composable
private fun MergedCard(vm: MainVm, t: com.happyfamily.jichulnote.data.Tx, splitView: Boolean) {
    val raws = load(t.id) { Engine.db.rawsOfTx(t.id) }.orEmpty()
    var assign by remember(t.id) { mutableStateOf<Set<Long>?>(null) }
    Card(pad = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CatIcon(t.category, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.merchant ?: "(가게 미확인)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(fullLabel(t.ts), fontSize = 13.sp, color = C.mute)
            }
            Text(num(t.amount), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().padding(start = 6.dp).border(width = 0.dp, color = Color.Transparent), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            raws.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 3.dp, height = 18.dp).background(C.greenSoft))
                    Spacer(Modifier.width(10.dp))
                    Text("${Engine.sourceLabel(r.sourceKey)} ${hmsLabel(r.ts)}", fontSize = 14.sp, color = C.sub, modifier = Modifier.weight(1f))
                    assign?.let { a ->
                        val two = r.id in a
                        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(C.chip)) {
                            listOf(false, true).forEach { b ->
                                Text(if (b) "2번" else "1번", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (two == b) Color.White else C.sub,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (two == b) C.green else Color.Transparent)
                                        .clickable { assign = if (b) a + r.id else a - r.id }.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            }
        }
        if (splitView) {
            Text("합치기 규칙은 그대로, 이 건만 예외로 기록했어요", fontSize = 12.sp, color = C.mute, modifier = Modifier.padding(top = 10.dp))
            return@Card
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (assign == null) {
                if (raws.size >= 2) SmallButton("나누기") {
                    if (raws.size == 2) doSplit(vm, t.id, setOf(raws[1].id))
                    else vm.io { assign = Engine.proposeSplit(t.id).second }
                }
            } else {
                Text("어느 결제인지 1번·2번으로 나눠주세요", fontSize = 12.sp, color = C.mute, modifier = Modifier.weight(1f))
                Text("취소", color = C.sub, fontSize = 14.sp, modifier = Modifier.clickable { assign = null }.padding(8.dp))
                val a = assign!!
                SmallButton("이대로 나누기") { if (a.isNotEmpty() && a.size < raws.size) { doSplit(vm, t.id, a); assign = null } else vm.toast("1번과 2번에 하나 이상씩 있어야 해요") }
            }
        }
    }
}

private fun doSplit(vm: MainVm, txId: Long, b: Set<Long>) {
    vm.io {
        val u = Engine.split(txId, b) ?: return@io
        vm.undoable("2건으로 나눴어요 · 합치기 규칙은 그대로예요") { Engine.undoSplit(u) }
    }
}

// ------------------------------------------------------------------ 내가 알려준 답
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(vm: MainVm) {
    val rules = load { Engine.rules() }
    var open by remember { mutableStateOf(vm.ruleFocus) }
    var editingName by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { vm.ruleFocus = null }
    val f = SimpleDateFormat("M/d", Locale.KOREA)
    Column(Modifier.fillMaxSize()) {
        SubHeader(vm, "내가 알려준 답", rules?.let { "규칙 ${it.size}개" })
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (rules != null && rules.isEmpty()) item { Empty("아직 규칙이 없어요.\n질문에 답하거나 분류를 직접 고치면 여기에 기록돼요.") }
            items(rules.orEmpty().sortedByDescending { it.id == open }, key = { it.id }) { r ->
                Card(pad = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { open = if (open == r.id) null else r.id }) {
                            Text(r.label.substringBeforeLast("→").trim() + " → " + r.category, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            val how = if (r.origin == "EDIT") "내가 고침" else "질문에 답함"
                            r.merchant?.let { Text("가게 이름 '$it'", fontSize = 14.sp, color = C.sub) }
                            Text("${f.format(r.createdAt)} $how · ${r.hits}건 적용${if (r.mode == "SUGGEST") " · 다음에 먼저 제안" else ""} · 탭해서 고치기", fontSize = 13.sp, color = C.mute)
                        }
                        Icon(Icons.Outlined.DeleteOutline, "삭제", tint = C.mute, modifier = Modifier.clip(CircleShape).clickable {
                            vm.io {
                                Engine.db.deleteRule(r.id); com.happyfamily.jichulnote.data.Db.bump()
                                vm.undoable("규칙을 지웠어요") { Engine.db.addRule(r.keyword, r.label, r.minAmt, r.maxAmt, r.category, r.merchant, r.mode, r.origin); com.happyfamily.jichulnote.data.Db.bump() }
                            }
                        }.padding(8.dp))
                    }
                    if (open == r.id) {
                        Spacer(Modifier.height(6.dp))
                        val shown = r.merchant ?: r.label.substringAfter("“").substringBefore("”").removeSuffix(" 이체")
                        InlineField(androidx.compose.material.icons.Icons.Outlined.Storefront, "가게 이름", shown, editingName == r.id,
                            androidx.compose.ui.text.input.KeyboardType.Text, shown, { editingName = r.id }) { v ->
                            editingName = null
                            if (v.trim().isNotEmpty() && v.trim() != shown) vm.io {
                                Engine.renameRule(r, v)
                                vm.toast("'${v.trim()}'(으)로 고쳤어요. 같은 이름의 내역도 함께 바뀌었어요")
                            }
                        }
                        if (r.merchant != null) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                            SmallButton("이름 지우기 · 문자에 온 이름 쓰기", C.sub) {
                                vm.io { val n = Engine.clearRuleName(r); vm.toast("이름을 지웠어요. 내역 ${n}건은 문자에 온 이름으로 되돌렸어요") }
                            }
                        }
                        Text("분류", fontSize = 13.sp, color = C.mute)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Categories.EXPENSE.forEach { c -> CatPill(c, c == r.category) { vm.io { Engine.db.setRuleCategory(r.id, c); com.happyfamily.jichulnote.data.Db.bump() }; open = null } }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 합치기 규칙
@Composable
fun MergeRulesScreen(vm: MainVm) {
    val rules = load { Engine.mrules() }
    Column(Modifier.fillMaxSize()) {
        SubHeader(vm, "합치기 규칙", rules?.let { "${it.size}개" })
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (rules != null && rules.isEmpty()) item { Empty("아직 규칙이 없어요.\n같은 결제인지 답하면 그 조합을 기억해요.") }
            items(rules.orEmpty(), key = { it.id }) { r ->
                Card(pad = 16.dp) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(Engine.comboLabel(r.combo), fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), lineHeight = 21.sp)
                        Icon(Icons.Outlined.DeleteOutline, "삭제", tint = C.mute, modifier = Modifier.clip(CircleShape).clickable {
                            vm.io { Engine.db.deleteMRule(r.id); com.happyfamily.jichulnote.data.Db.bump() }
                        }.padding(6.dp))
                    }
                    Text("${r.hits}번 자동으로 합침", fontSize = 13.sp, color = C.mute)
                    Spacer(Modifier.height(10.dp))
                    Segments(listOf("묻지 않고 합치기", "매번 물어보기"), if (r.mode == "AUTO") 0 else 1) { i ->
                        vm.io { Engine.db.setMRule(r.combo, r.label, if (i == 0) "AUTO" else "ASK"); com.happyfamily.jichulnote.data.Db.bump() }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 문자 번호
@Composable
fun SendersScreen(vm: MainVm) {
    var tab by remember { mutableIntStateOf(0) }
    val all = load { Engine.db.senders("SMS") }
    var adding by remember { mutableStateOf(false) }
    var num by remember { mutableStateOf("") }
    val states = listOf("ON", "UNSURE", "OFF")
    Column(Modifier.fillMaxSize()) {
        SubHeader(vm, "문자 번호")
        Box(Modifier.padding(horizontal = 16.dp)) {
            Segments(listOf("기록 중 ${all?.count { it.state == "ON" } ?: 0}", "애매함 ${all?.count { it.state == "UNSURE" } ?: 0}", "제외 ${all?.count { it.state == "OFF" } ?: 0}"), tab) { tab = it }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                if (!adding) GhostButton("+ 번호 직접 추가", Modifier.fillMaxWidth()) { adding = true }
                else Card(pad = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(num, { num = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            textStyle = TextStyle(fontFamily = Pretendard, fontSize = 17.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(C.green),
                            modifier = Modifier.weight(1f), decorationBox = { inner -> Box { if (num.isEmpty()) Text("예: 15447200", color = C.mute, fontSize = 16.sp); inner() } })
                        SmallButton("추가") { if (num.isNotBlank()) { vm.io { Engine.addSmsSender(num, null) }; num = ""; adding = false; tab = 0 } }
                    }
                }
            }
            items(all.orEmpty().filter { it.state == states[tab] }, key = { it.key }) { s -> SenderCard(vm, s) }
        }
    }
}

@Composable
fun SenderCard(vm: MainVm, s: Sender, checked: Boolean = s.state == "ON", onToggle: (() -> Unit)? = null) {
    Card(pad = 14.dp) {
        Row(Modifier.clickable { if (onToggle != null) onToggle() else vm.io { Engine.setSender(s.key, s.state != "ON") } }, verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 2.dp).size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (checked) C.green else Color.White)
                .border(2.dp, if (checked) C.green else Color(0xFFC3CCC6), RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                if (checked) Icon(androidx.compose.material.icons.Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (s.kind == "APP") (s.label ?: s.key.substringAfter(':')) else s.key.substringAfter(':'), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (s.kind == "SMS" && s.label != null) { Spacer(Modifier.width(8.dp)); SrcTag(s.label) }
                }
                s.sample?.let { Text(it.replace("\n", " ").replace("[Web발신]", "").trim(), fontSize = 12.sp, color = C.mute, maxLines = 1, modifier = Modifier.padding(top = 2.dp)) }
                Text("${s.total}건 중 결제 형식 ${s.hits}건", fontSize = 12.sp, color = C.sub, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}


// ------------------------------------------------------------------ 수집할 앱
@Composable
fun AppsScreen(vm: MainVm) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val data = load {
        val seen = Engine.db.senders("APP")
        val pm = ctx.packageManager
        val installed = Engine.KNOWN_APPS.filter { (pkg, _) -> try { pm.getPackageInfo(pkg, 0); true } catch (_: Exception) { false } }
        val extra = installed.filter { (pkg, _) -> seen.none { it.key == "app:$pkg" } }.map { (pkg, label) -> Sender("app:$pkg", "APP", label, "ON", 0, 0, null, false) }
        seen + extra
    }
    Column(Modifier.fillMaxSize()) {
        SubHeader(vm, "수집할 앱")
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("켜진 앱의 알림에서 결제·입출금 내용을 읽어요. 목록에 없는 앱에서 결제 알림이 오면 기록할지 먼저 물어볼게요.", fontSize = 14.sp, color = C.sub, lineHeight = 20.sp) }
            if (data != null && data.isEmpty()) item { Empty("설치된 금융 앱을 찾지 못했어요.\n결제 알림이 오면 자동으로 여기에 추가돼요.") }
            items(data.orEmpty(), key = { it.key }) { s ->
                Card(pad = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(C.greenSoft), contentAlignment = Alignment.Center) {
                            Text((s.label ?: "?").take(1), fontWeight = FontWeight.Bold, color = C.greenDark, fontSize = 18.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.label ?: s.key.substringAfter(':'), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (s.hits > 0) "결제 알림 ${s.hits}건" else if (s.state == "UNSURE") "기록할지 물어보는 중" else "알림이 오면 기록해요", fontSize = 13.sp, color = C.mute)
                        }
                        Toggle(s.state == "ON") { on ->
                            vm.io {
                                if (Engine.db.sender(s.key) == null) Engine.db.upsertSender(s.copy(state = if (on) "ON" else "OFF"))
                                Engine.setSender(s.key, on)
                            }
                        }
                    }
                }
            }
        }
    }
}
