package com.happyfamily.jichulnote.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happyfamily.jichulnote.data.Raw
import com.happyfamily.jichulnote.data.Tx
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.engine.Q
import com.happyfamily.jichulnote.parse.Categories
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

@Composable
fun MonthChip(vm: MainVm) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0xCCFFFFFF)).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.ChevronLeft, "이전 달", tint = C.sub, modifier = Modifier.clip(CircleShape).clickable { vm.month = vm.month.minusMonths(1) }.padding(4.dp))
        Icon(Icons.Outlined.CalendarMonth, null, tint = C.green, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text("${vm.month.year}년 ${vm.month.monthValue}월", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Outlined.ChevronRight, "다음 달", tint = if (vm.month < YearMonth.now()) C.sub else C.line,
            modifier = Modifier.clip(CircleShape).clickable(enabled = vm.month < YearMonth.now()) { vm.month = vm.month.plusMonths(1) }.padding(4.dp))
    }
}

@Composable
fun HistoryScreen(vm: MainVm) {
    val month = vm.month
    val list = load(month) { val (a, b) = Stats.range(month); Engine.db.txBetween(a, b) }
    val qs = load { Engine.questions() }
    val mergedCount = load { Engine.db.mergedTx("AUTO").size + Engine.db.mergedTx("MANUAL").size } ?: 0
    BackHandler(enabled = vm.expandedTx != null) { vm.expandedTx = null }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("내역") { MonthChip(vm) }
        Box(Modifier.padding(horizontal = 16.dp)) {
            Segments(listOf("전체", "지출", "수입", "물어볼 것"), vm.histFilter, mapOf(3 to (qs?.size ?: 0))) { vm.histFilter = it; vm.expandedTx = null }
        }
        Spacer(Modifier.height(12.dp))
        if (vm.histFilter == 3) {
            QuestionList(vm, qs.orEmpty())
            return@Column
        }
        val shown = list.orEmpty().filter {
            when (vm.histFilter) { 1 -> it.type == "OUT"; 2 -> it.type != "OUT"; else -> true }
        }
        val days = shown.groupBy { Instant.ofEpochMilli(it.ts).atZone(ZoneId.systemDefault()).toLocalDate() }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (mergedCount > 0) item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xB3FFFFFF)).clickable { vm.pages.add(Page.MERGED) }
                        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.MergeType, null, tint = C.green)
                    Spacer(Modifier.width(10.dp))
                    Text("합친 기록 ${mergedCount}건 · 잘못 합쳐진 건 나눌 수 있어요", fontSize = 14.sp, color = C.sub, modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.ChevronRight, null, tint = C.mute)
                }
            }
            if (list != null && shown.isEmpty()) item {
                Text("이 달에는 기록이 없어요.", color = C.mute, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center)
            }
            days.forEach { (day, txs) ->
                item(key = day.toString()) {
                    Card(pad = 16.dp) {
                        val dayLabel = SimpleDateFormat("M월 d일 (E)", Locale.KOREA).format(txs.first().ts)
                        val sum = Stats.spend(Stats.counted(txs))
                        Text("$dayLabel · ${if (sum > 0) "-" else "+"}${num(kotlin.math.abs(sum))}", fontSize = 13.sp, color = C.mute)
                        txs.forEachIndexed { i, t ->
                            if (i > 0) Divider()
                            val tag = when {
                                t.mergeWith != null -> "같은 결제?"
                                t.status == "ASK" -> "물어볼 것"
                                t.mergeState == "AUTO" || t.mergeState == "MANUAL" -> "합침"
                                t.manual -> "직접"
                                else -> null
                            }
                            TxRow(
                                t.category, t.merchant ?: "(가게 미확인)", "${hmLabel(t.ts)} · ${t.method ?: ""}", tag, signed(t.type, t.amount),
                                if (t.type == "OUT") (if (t.mergeWith != null) C.mute else C.ink) else C.income,
                            ) { vm.expandedTx = if (vm.expandedTx == t.id) null else t.id }
                            if (vm.expandedTx == t.id) EditCard(vm, t)
                        }
                    }
                }
            }
        }
    }
}

/** 값을 탭하면 그 자리에서 바로 고친다 (수정 버튼·길게 누르기 없음) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditCard(vm: MainVm, t: Tx) {
    val ctx = LocalContext.current
    var editing by remember(t.id) { mutableStateOf<String?>(null) }
    var showRaw by remember(t.id) { mutableStateOf(false) }
    var rename by remember(t.id) { mutableStateOf<RenameAsk?>(null) }
    val why = load(t.id, t.category, t.merchant, t.status) { Engine.explain(t) }
    val raws = load(t.id, t.mergeState) { Engine.db.rawsOfTx(t.id) }.orEmpty()
    BackHandler(enabled = editing != null) { editing = null }

    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFFF7FAF8))
            .border(1.5.dp, C.greenSoft, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text("값을 탭하면 바로 고쳐져요", fontSize = 12.sp, color = C.mute, modifier = Modifier.align(Alignment.End).padding(top = 6.dp))
        why?.let { w ->
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("이렇게 기록된 이유", fontSize = 12.sp, color = C.mute)
                Text("받은 곳 · ${w.sources.joinToString(", ").ifEmpty { "알 수 없음" }}", fontSize = 14.sp, lineHeight = 20.sp)
                if (w.rule != null) {
                    Text("${w.how}: ${w.rule.label}${w.rule.merchant?.let { " · 이름 '$it'" } ?: ""}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        SmallButton("이 규칙 고치기") { vm.ruleFocus = w.rule.id; vm.expandedTx = null; vm.pages.add(Page.RULES) }
                    }
                } else Text(w.how, fontSize = 14.sp, color = C.sub)
            }
        }
        InlineField(Icons.Outlined.Paid, "금액", num(t.amount) + "원", editing == "amt", KeyboardType.Number, t.amount.toString(), { editing = "amt" }) { v ->
            editing = null; v.filter { it.isDigit() }.toLongOrNull()?.takeIf { it > 0 }?.let { a -> vm.io { Engine.updateTx(t.copy(amount = a)) } }
        }
        Divider()
        InlineField(Icons.Outlined.Storefront, if (t.type == "OUT") "가게" else "보낸 곳", t.merchant ?: "탭해서 입력", editing == "mer", KeyboardType.Text, t.merchant ?: "", { editing = "mer" }) { v ->
            editing = null
            val nn = v.trim().ifEmpty { null }; val old = t.merchant
            vm.io {
                if (nn == null) { // 지우면 문자에 온 이름으로
                    val scope = old?.let { Engine.renameScope(it) } ?: (0 to 0)
                    if (old == null || (scope.first <= 1 && scope.second == 0)) { if (Engine.originalName(t.id) != null) Engine.restoreName(t.id) else Engine.updateTx(t.copy(merchant = null)) }
                    else rename = RenameAsk(old, "", scope.first, scope.second)
                    return@io
                }
                val scope = if (old != null && nn != old) Engine.renameScope(old) else 0 to 0
                if (scope.first <= 1 && scope.second == 0) Engine.updateTx(t.copy(merchant = nn))
                else rename = RenameAsk(old!!, nn, scope.first, scope.second)
            }
        }
        val orig = why?.original
        if (orig != null && orig != t.merchant && rename == null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("문자에 온 이름 · $orig", fontSize = 13.sp, color = C.mute, modifier = Modifier.weight(1f))
                SmallButton("이름 지우기", C.sub) {
                    val old = t.merchant
                    vm.io {
                        val scope = old?.let { Engine.renameScope(it) } ?: (0 to 0)
                        if (old == null || (scope.first <= 1 && scope.second == 0)) { Engine.restoreName(t.id); vm.toast("문자에 온 이름으로 되돌렸어요") }
                        else rename = RenameAsk(old, "", scope.first, scope.second)
                    }
                }
            }
        }
        rename?.let { r ->
            Column(
                Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(C.amberSoft).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val restore = r.new.isEmpty()
                val what = "'${r.old}'(으)로 기록된 ${r.count}건${if (r.rules > 0) "과 내가 알려준 답 ${r.rules}개" else ""}"
                Text(if (restore) "$what 모두 이름을 지우고 문자에 온 이름 그대로 쓸까요?" else "$what 모두 '${r.new}'(으)로 바꿀까요?", fontSize = 14.sp, lineHeight = 20.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("이 건만", Modifier.weight(1f)) {
                        vm.io { if (restore) Engine.restoreName(t.id) else Engine.updateTx(t.copy(merchant = r.new)) }; rename = null
                    }
                    PrimaryButton(if (restore) "모두 지우기" else "모두 바꾸기", Modifier.weight(1.3f)) {
                        rename = null
                        if (restore) vm.io { val n = Engine.restoreNames(r.old); vm.toast("${n}건을 문자에 온 이름으로 되돌렸어요") }
                        else vm.io { val n = Engine.renameMerchantAll(r.old, r.new); vm.undoable("${n}건을 '${r.new}'(으)로 바꿨어요") { Engine.renameMerchantAll(r.new, r.old) } }
                    }
                }
            }
        }
        Divider()
        Row(Modifier.fillMaxWidth().clickable { editing = if (editing == "cat") null else "cat" }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Category, null, tint = C.mute, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp)); Text("분류", fontSize = 15.sp, color = C.sub, modifier = Modifier.weight(1f))
            val s = catStyle(t.category)
            Text(t.category ?: "정해주세요", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = s.color,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(s.bg).padding(horizontal = 12.dp, vertical = 5.dp))
        }
        if (editing == "cat") {
            FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (t.type == "OUT") Categories.EXPENSE else Categories.INCOME).forEach { c ->
                    CatPill(c, c == t.category) {
                        editing = null
                        val old = t.category; val oldStatus = t.status; val oldReason = t.askReason
                        vm.io {
                            val rid = Engine.editCategory(t.id, c)
                            val msg = if (rid != null) "앞으로 '${t.merchant}'${if (hasBatchim(t.merchant ?: "")) "은" else "는"} $c(으)로 기록해요" else "$c(으)로 바꿨어요"
                            vm.undoable(msg) {
                                rid?.let { Engine.db.deleteRule(it) }
                                Engine.db.txById(t.id)?.let { Engine.updateTx(it.copy(category = old, status = oldStatus, askReason = oldReason)) }
                            }
                        }
                    }
                }
            }
        }
        Divider()
        InlineField(Icons.Outlined.CreditCard, "결제수단", t.method ?: "탭해서 입력", editing == "met", KeyboardType.Text, t.method ?: "", { editing = "met" }) { v ->
            editing = null; vm.io { Engine.updateTx(t.copy(method = v.trim().ifEmpty { null })) }
        }
        Divider()
        Row(Modifier.fillMaxWidth().clickable {
            val c = Calendar.getInstance().apply { timeInMillis = t.ts }
            DatePickerDialog(ctx, { _, y, m, d ->
                TimePickerDialog(ctx, { _, h, mi ->
                    val n = Calendar.getInstance().apply { set(y, m, d, h, mi, 0) }
                    vm.io { Engine.updateTx(t.copy(ts = n.timeInMillis)) }
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Schedule, null, tint = C.mute, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp)); Text("날짜", fontSize = 15.sp, color = C.sub, modifier = Modifier.weight(1f))
            Text(fullLabel(t.ts), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Divider()
        InlineField(Icons.Outlined.Sell, "메모", t.memo ?: "탭해서 입력", editing == "memo", KeyboardType.Text, t.memo ?: "", { editing = "memo" }) { v ->
            editing = null; vm.io { Engine.updateTx(t.copy(memo = v.trim().ifEmpty { null })) }
        }
        Divider()
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (raws.isNotEmpty()) SmallButton(if (showRaw) "원문 닫기" else "원문 ${raws.size}개", C.sub) { showRaw = !showRaw }
            if (raws.size >= 2) SmallButton("나누기") { vm.pages.add(Page.MERGED); vm.expandedTx = null }
            if (t.mergeWith != null) SmallButton("같은 결제인지 답하기", C.amber) { vm.histFilter = 3; vm.expandedTx = null }
            Spacer(Modifier.weight(1f))
            Text("삭제", color = C.red, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                vm.expandedTx = null
                vm.io { val r = Engine.deleteTx(t); vm.undoable("삭제했어요") { Engine.restoreTx(t, r) } }
            }.padding(8.dp))
        }
        if (showRaw) Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            raws.forEach { r -> Text("${Engine.sourceLabel(r.sourceKey)} · ${hmsLabel(r.ts)}", fontSize = 12.sp, color = C.mute); RawBox(r.body) }
        }
    }
}

@Composable
fun InlineField(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, shown: String, editing: Boolean, kb: KeyboardType, initial: String,
    onStart: () -> Unit, onDone: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth().clickable(enabled = !editing, onClick = onStart).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = C.mute, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 15.sp, color = C.sub)
        Spacer(Modifier.width(12.dp))
        if (editing) {
            var v by remember { mutableStateOf(initial) }
            val fr = remember { FocusRequester() }
            LaunchedEffect(Unit) { fr.requestFocus() }
            BasicTextField(
                v, { v = it }, singleLine = true,
                textStyle = TextStyle(fontFamily = Pretendard, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = C.ink, textAlign = TextAlign.End),
                cursorBrush = SolidColor(C.green),
                keyboardOptions = KeyboardOptions(keyboardType = kb, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone(v) }),
                modifier = Modifier.weight(1f).focusRequester(fr).padding(vertical = 2.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("완료", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.green).clickable { onDone(v) }.padding(horizontal = 10.dp, vertical = 5.dp))
        } else {
            Text(shown, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f),
                color = if (shown == "탭해서 입력") C.mute else C.ink)
        }
    }
}

// ------------------------------------------------------------------ 물어볼 것
@Composable
fun QuestionList(vm: MainVm, qs: List<Q>) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (qs.isEmpty()) item {
            Card {
                Icon(Icons.Outlined.CheckCircle, null, tint = C.green, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(10.dp))
                Text("물어볼 것이 없어요", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("애매한 결제가 생기면 임의로 정하지 않고, 여기와 알림으로 바로 물어볼게요.", fontSize = 14.sp, color = C.sub, lineHeight = 20.sp)
            }
        }
        itemsIndexedQ(qs) { i, q ->
            val head = "질문 ${i + 1}/${qs.size}"
            when (q) {
                is Q.Cat -> CatQuestion(vm, q, head)
                is Q.Merge -> MergeQuestion(vm, q, head)
                is Q.RawQ -> RawQuestion(vm, q, head)
                is Q.SenderQ -> SenderQuestion(vm, q, head)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexedQ(qs: List<Q>, content: @Composable (Int, Q) -> Unit) {
    items(qs.size, key = { qs[it].key }) { i -> content(i, qs[i]) }
}

@Composable
fun QHead(head: String, right: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(50)).background(C.amberSoft).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ChatBubbleOutline, null, tint = C.amber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(head, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9A6A12))
        }
        Spacer(Modifier.weight(1f))
        Text(right, fontSize = 13.sp, color = C.mute)
    }
}

@Composable
fun QText(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(C.green), contentAlignment = Alignment.Center) { Text("?", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
fun CheckLine(checked: Boolean, text: String, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggle).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (checked) C.green else Color.White).border(2.dp, if (checked) C.green else Color(0xFFC3CCC6), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) { if (checked) Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 14.sp, color = C.ink, lineHeight = 20.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatQuestion(vm: MainVm, q: Q.Cat, head: String) {
    val t = q.tx
    var pick by remember(t.id) { mutableStateOf(t.suggest) }
    var name by remember(t.id) { mutableStateOf("") }
    val sugName = load(t.id) { Engine.suggestName(t) }
    LaunchedEffect(sugName) { if (name.isEmpty() && sugName != null) name = sugName }
    var remember by remember(t.id) { mutableStateOf(true) }
    Card(border = C.yellow) {
        QHead(head, "${q.raw?.let { Engine.sourceLabel(it.sourceKey) } ?: t.method ?: ""} · ${timeLabel(t.ts)}")
        Spacer(Modifier.height(12.dp))
        q.raw?.let { RawBox(it.body) }
        Spacer(Modifier.height(12.dp))
        Text("${won(t.amount)}${t.merchant?.let { " · $it" } ?: ""}", fontSize = 15.sp, color = C.sub, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        QText(t.askReason ?: "어떤 지출인가요?")
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val cats = listOfNotNull(t.suggest) + Categories.EXPENSE.filter { it != t.suggest }
            cats.forEach { c -> CatPill(c, pick == c) { pick = c } }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Storefront, null, tint = C.green, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (t.suggest == "이체") "받는 사람" else "가게 이름", fontSize = 15.sp, color = C.sub)
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                name, { name = it }, singleLine = true, textStyle = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = C.ink),
                cursorBrush = SolidColor(C.green), modifier = Modifier.weight(1f),
                decorationBox = { inner -> Box { if (name.isEmpty()) Text(if (t.pg) "실제 가게 (선택)" else t.merchant ?: "선택", color = C.mute, fontSize = 15.sp); inner() } },
            )
            if (name.isNotEmpty()) Text("지우기", fontSize = 13.sp, color = C.sub, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { name = "" }.padding(6.dp))
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(C.green))
        Spacer(Modifier.height(6.dp))
        val m = t.merchant ?: "이 가게"
        CheckLine(remember, if (t.pg) "답을 기록하고, 다음 ${m} 결제엔 이 분류를 먼저 제안" else "답을 기록하고, 다음부터 '${m}'${if (hasBatchim(m)) "은" else "는"} 묻지 않고 이 분류로") { remember = !remember }
        if (q.sameCount > 1) Text("같은 곳 결제 ${q.sameCount}건에 함께 적용돼요", fontSize = 13.sp, color = C.green, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(12.dp))
        PrimaryButton("저장하고 다음 질문 →", Modifier.fillMaxWidth(), enabled = pick != null) {
            val c = pick ?: return@PrimaryButton
            vm.io { Engine.answerCategory(t.id, c, name, remember) }
        }
        Text("결제가 아니에요", fontSize = 13.sp, color = C.mute, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).clickable {
            vm.io { val r = Engine.deleteTx(t); vm.undoable("기록에서 뺐어요") { Engine.restoreTx(t, r) } }
        })
    }
}

@Composable
fun MergeQuestion(vm: MainVm, q: Q.Merge, head: String) {
    val others = q.items.drop(1)
    var checked by remember(q.key) { mutableStateOf(others.map { it.first.id }.toSet()) }
    var always by remember(q.key) { mutableStateOf(true) }
    Card(border = C.yellow) {
        QHead(head, timeLabel(q.target.ts))
        Spacer(Modifier.height(10.dp))
        Text("같은 결제인가요?", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        val span = q.items.maxOf { it.first.ts } - q.items.minOf { it.first.ts }
        Text("${if (span < 60_000) "1분" else "${span / 60_000 + 1}분"} 안에 같은 금액이 ${q.items.size}곳에서 왔어요", fontSize = 14.sp, color = C.sub)
        Spacer(Modifier.height(6.dp))
        Text("${won(q.target.amount)}${(q.target.merchant ?: others.firstNotNullOfOrNull { it.first.merchant })?.let { " · $it" } ?: ""}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, C.line, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
            q.items.forEachIndexed { i, (tx, raws) ->
                if (i > 0) Divider()
                val r = raws.firstOrNull()
                val on = i == 0 || tx.id in checked
                Row(Modifier.fillMaxWidth().clickable(enabled = i > 0) { checked = if (tx.id in checked) checked - tx.id else checked + tx.id }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 2.dp).size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (on) C.green else Color.White)
                        .border(2.dp, if (on) C.green else Color(0xFFC3CCC6), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                        if (on) Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r?.let { Engine.sourceLabel(it.sourceKey) } ?: (tx.method ?: "기록"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (on) C.ink else C.mute)
                            Spacer(Modifier.width(6.dp)); SrcTag(hmsLabel(r?.ts ?: tx.ts))
                            if (!on) { Spacer(Modifier.width(6.dp)); SrcTag("따로 기록") }
                        }
                        Text((r?.body ?: "").replace("\n", " ").take(60), fontSize = 12.sp, color = C.mute, maxLines = 1)
                    }
                }
            }
        }
        Text("체크를 풀면 그 건만 따로 기록돼요", fontSize = 12.sp, color = C.mute, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        Text("앞으로 이 조합이 오면", fontSize = 13.sp, color = C.sub)
        RadioLine(always, "묻지 않고 합치기", q.comboLabel + " · 합친 기록에서 언제든 나눌 수 있어요") { always = true }
        RadioLine(!always, "매번 물어보기", null) { always = false }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("모두 따로", Modifier.weight(1f)) { vm.io { Engine.answerMergeGroup(q.target.id, emptySet(), others.map { it.first.id }, "ASK") } }
            val n = checked.size + 1
            PrimaryButton(if (n == q.items.size) "1건으로 합치기" else "${n}건을 1건으로", Modifier.weight(1.5f)) {
                vm.io { Engine.answerMergeGroup(q.target.id, checked, others.map { it.first.id }, if (always) "AUTO" else "ASK") }
            }
        }
    }
}

@Composable
fun RadioLine(on: Boolean, title: String, sub: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 1.dp).size(22.dp).clip(CircleShape).border(if (on) 7.dp else 2.dp, if (on) C.green else Color(0xFFC3CCC6), CircleShape))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (sub != null) Text(sub, fontSize = 12.sp, color = C.mute, lineHeight = 17.sp)
        }
    }
}

@Composable
fun RawQuestion(vm: MainVm, q: Q.RawQ, head: String) {
    Card(border = C.yellow) {
        QHead(head, "${Engine.sourceLabel(q.raw.sourceKey)} · ${timeLabel(q.raw.ts)}")
        Spacer(Modifier.height(12.dp)); RawBox(q.raw.body); Spacer(Modifier.height(12.dp))
        QText("${q.raw.note ?: "내용을 확실히 읽지 못했어요"}. 이 문자는 결제인가요?")
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("결제 아님", Modifier.weight(1f)) { vm.io { Engine.dismissRaw(q.raw.id) } }
            PrimaryButton("금액 직접 입력", Modifier.weight(1.4f)) { vm.addSheet = AddDraft(rawId = q.raw.id, rawText = q.raw.body) }
        }
    }
}

@Composable
fun SenderQuestion(vm: MainVm, q: Q.SenderQ, head: String) {
    val isApp = q.s.kind == "APP"
    Card(border = C.yellow) {
        QHead(head, if (isApp) "앱 알림" else "문자")
        Spacer(Modifier.height(10.dp))
        QText("새 ${if (isApp) "앱" else "번호"}에서 결제 내용이 ${q.s.hits}건 왔어요. 앞으로 기록할까요?")
        Spacer(Modifier.height(8.dp))
        Text("${q.s.label ?: ""} ${if (isApp) "" else q.s.key.substringAfter(':')}".trim(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        q.s.sample?.let { RawBox(it) }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("기록 안 함", Modifier.weight(1f)) { vm.io { Engine.answerSender(q.s.key, false) } }
            PrimaryButton("앞으로 기록", Modifier.weight(1.4f)) { vm.io { Engine.answerSender(q.s.key, true) } }
        }
    }
}

data class RenameAsk(val old: String, val new: String, val count: Int, val rules: Int)
