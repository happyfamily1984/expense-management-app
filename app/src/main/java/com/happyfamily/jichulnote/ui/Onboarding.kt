package com.happyfamily.jichulnote.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happyfamily.jichulnote.R
import com.happyfamily.jichulnote.data.Sender
import com.happyfamily.jichulnote.engine.Engine
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun Onboarding(vm: MainVm) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        if (vm.step in 1..4) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(4) { i -> Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i < vm.step) C.green else Color(0xFFD5DFD8))) }
            }
        }
        when (vm.step) {
            0 -> Welcome(vm)
            1 -> SurveyStep(vm)
            2 -> SenderStep(vm)
            3 -> DeepStep(vm)
            4 -> DedupeStep(vm)
            else -> DoneStep(vm)
        }
    }
}

@Composable
private fun StepTitle(title: String, n: Int?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), lineHeight = 32.sp)
        if (n != null) Text("$n/4", fontSize = 15.sp, color = C.mute)
    }
}

@Composable
private fun Welcome(vm: MainVm) {
    val ctx = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Perms.sms(ctx)) { vm.step = 1; vm.startSurvey() } else denied = true
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(20.dp))
        Image(painterResource(R.drawable.hero_wallet), null, Modifier.size(150.dp).align(Alignment.CenterHorizontally))
        Text("지출노트를 시작해요", fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text("처음 한 번 받은 문자를 읽어 지출 기록을 만들어요.\n확실하지 않은 건 임의로 정하지 않고 꼭 물어볼게요.", fontSize = 15.sp, color = C.sub,
            textAlign = TextAlign.Center, lineHeight = 22.sp, modifier = Modifier.fillMaxWidth())
        Card(pad = 18.dp) {
            listOf(
                "받은 문자를 한 번 크게 훑어 결제 문자를 보내는 번호를 찾아요",
                "찾은 번호가 맞는지 확인받고, 넣고 뺄 수 있어요",
                "확정한 번호의 문자만 자세히 읽어 기록해요",
                "같은 결제가 여러 번 온 건 합칠지 물어봐요",
            ).forEachIndexed { i, s ->
                Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(C.greenSoft), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.greenDark)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(s, fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Outlined.Lock, null, tint = C.mute, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text("문자는 기기 안에서만 읽고, 밖으로 보내지 않아요", fontSize = 13.sp, color = C.mute)
        }
        Spacer(Modifier.weight(1f))
        if (denied) Text("문자 권한이 없으면 지난 문자를 불러올 수 없어요. 설정에서 언제든 다시 할 수 있어요.", fontSize = 13.sp, color = C.red, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (!Engine.full) {
            Text("지금 설치한 건 기본판이에요. 직접 입력·분석은 바로 쓸 수 있고, 전체판으로 업데이트하면 문자·은행 앱 알림 자동 기록이 켜져요.",
                fontSize = 14.sp, color = Color(0xFF7A6430), lineHeight = 21.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.amberSoft).padding(16.dp))
            PrimaryButton("기본판으로 시작", Modifier.fillMaxWidth()) { vm.finishOnboarding() }
        } else {
            PrimaryButton("문자 권한 허용하고 시작", Modifier.fillMaxWidth()) {
                if (Perms.sms(ctx)) { vm.step = 1; vm.startSurvey() } else launcher.launch(Perms.runtime)
            }
            Text("문자 없이 앱 알림만으로 시작", fontSize = 14.sp, color = C.sub, modifier = Modifier.align(Alignment.CenterHorizontally).clickable { vm.step = 5 }.padding(8.dp))
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun SurveyStep(vm: MainVm) {
    val p = vm.survey
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepTitle(if (vm.surveyDone) "문자를 다 훑었어요" else "문자 전체 훑어보기", 1)
        Card(pad = 24.dp) {
            Text(if (vm.surveyDone) "받은 문자를 모두 훑었어요" else "받은 문자 전체를 한 번 훑고 있어요", fontSize = 14.sp, color = C.sub, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(8.dp))
            Text("${num((p?.done ?: 0).toLong())} / ${num((p?.total ?: 0).toLong())}", fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(14.dp))
            val ratio = if ((p?.total ?: 0) > 0) p!!.done.toFloat() / p.total else 0f
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE6EEE9))) {
                Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(C.green))
            }
            Spacer(Modifier.height(8.dp))
            p?.firstTs?.let { Text("${SimpleDateFormat("yyyy년 M월", Locale.KOREA).format(it)} ~ 오늘", fontSize = 13.sp, color = C.mute, modifier = Modifier.align(Alignment.CenterHorizontally)) }
        }
        Card(pad = 18.dp) {
            Text("지금까지 찾은 것", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("대략적인 1차 훑기", fontSize = 12.sp, color = C.mute)
            Spacer(Modifier.height(4.dp))
            StatLine("결제 문자를 보낸 번호", "${p?.senders ?: 0}개")
            Divider(); StatLine("결제·출금으로 보이는 문자", "${num((p?.txLike ?: 0).toLong())}건")
            Divider(); StatLine("광고·인증번호·청구 안내", "${num((p?.noise ?: 0).toLong())}건", C.mute)
        }
        Text("이 단계에서는 아무것도 기록하지 않아요.\n훑기가 끝나면 지출 관련 번호가 맞는지 먼저 물어볼게요.", fontSize = 14.sp, color = Color(0xFF7A6430), lineHeight = 21.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.amberSoft).padding(16.dp))
        Spacer(Modifier.weight(1f))
        PrimaryButton(if (vm.surveyDone) "번호 확인하기" else "훑는 중…", Modifier.fillMaxWidth().padding(bottom = 10.dp), enabled = vm.surveyDone) { vm.step = 2 }
    }
}

@Composable
private fun StatLine(a: String, b: String, color: Color = C.ink) {
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Text(a, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(b, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun SenderStep(vm: MainVm) {
    val all = load { Engine.db.senders("SMS") }
    var tab by remember { mutableIntStateOf(0) }
    val checked = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(all) { all?.forEach { if (!checked.containsKey(it.key)) checked[it.key] = it.state == "ON" } }
    var adding by remember { mutableStateOf(false) }
    var num by remember { mutableStateOf("") }
    val groups = listOf("ON", "UNSURE", "OFF")
    val list = all.orEmpty().filter { it.state == groups[tab] }.let { l -> if (tab == 2) l.sortedByDescending { it.hits } else l }
    Column(Modifier.fillMaxSize()) {
        StepTitle("이 번호들이 지출 문자 맞나요?", 2)
        Box(Modifier.padding(horizontal = 16.dp)) {
            Segments(
                listOf("지출로 보임 ${all?.count { it.state == "ON" } ?: 0}", "애매함 ${all?.count { it.state == "UNSURE" } ?: 0}", "제외 ${all?.count { it.state == "OFF" } ?: 0}"), tab,
            ) { tab = it }
        }
        Text(
            when (tab) { 0 -> "결제 문자 형식이 많은 번호예요. 아닌 건 체크를 풀어주세요"; 1 -> "금액은 있지만 확실하지 않아요. 직접 골라주세요"; else -> "결제와 관계없어 보이는 번호예요. 필요한 건 체크하세요" },
            fontSize = 13.sp, color = C.sub, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (all != null && list.isEmpty()) item { Empty("해당하는 번호가 없어요") }
            items(list, key = { it.key }) { s ->
                SenderCard(vm, s, checked[s.key] == true) { checked[s.key] = checked[s.key] != true }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (adding) Card(pad = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(num, { num = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        textStyle = TextStyle(fontFamily = Pretendard, fontSize = 17.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(C.green),
                        modifier = Modifier.weight(1f), decorationBox = { inner -> Box { if (num.isEmpty()) Text("번호 입력 (예: 15447200)", color = C.mute, fontSize = 16.sp); inner() } })
                    SmallButton("추가") {
                        if (num.isNotBlank()) {
                            val n = Engine.normalizeNumber(num)
                            vm.io { Engine.db.upsertSender(Sender("sms:$n", "SMS", null, "ON", 0, 0, null, false)); com.happyfamily.jichulnote.data.Db.bump() }
                            checked["sms:$n"] = true; num = ""; adding = false; tab = 0
                        }
                    }
                }
            }
            val count = checked.count { it.value }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("+ 번호 직접 추가", Modifier.weight(1f)) { adding = !adding }
                PrimaryButton("${count}개로 확정", Modifier.weight(1.3f), enabled = count > 0) {
                    vm.io {
                        Engine.db.tx { all.orEmpty().forEach { s -> Engine.db.upsertSender(s.copy(state = if (checked[s.key] == true) "ON" else if (s.state == "UNSURE") "OFF" else s.state.let { st -> if (st == "ON") "OFF" else st }, asked = false)) } }
                        com.happyfamily.jichulnote.data.Db.bump()
                        vm.step = 3; vm.startDeep()
                    }
                }
            }
        }
    }
}

@Composable
private fun DeepStep(vm: MainVm) {
    val (done, total, found) = vm.deep
    LaunchedEffect(vm.deepDone) {
        if (vm.deepDone) vm.step = if (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Engine.mergeQuestions().isNotEmpty() }) 4 else 5
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StepTitle("확정한 번호를 자세히 읽는 중", 3)
        Card(pad = 24.dp) {
            Text("기록한 결제", fontSize = 14.sp, color = C.sub, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text("${num(found.toLong())}건", fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(14.dp))
            val ratio = if (total > 0) done.toFloat() / total else 0f
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE6EEE9))) {
                Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(C.green))
            }
            Spacer(Modifier.height(8.dp))
            Text("${num(done.toLong())} / ${num(total.toLong())}", fontSize = 13.sp, color = C.mute, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        Text("가게 이름·금액·결제수단을 읽고, 분류가 확실하지 않은 건 '물어볼 것'에 모아둬요.", fontSize = 14.sp, color = C.sub, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

@Composable
private fun DedupeStep(vm: MainVm) {
    val qs = load { Engine.mergeQuestions() }
    val total = load { Engine.db.allTx().size } ?: 0
    var open by remember { mutableStateOf<String?>(null) }
    val always = remember { mutableStateMapOf<String, Boolean>() }
    val byCombo = qs.orEmpty().groupBy { it.combo }
    Column(Modifier.fillMaxSize()) {
        StepTitle("같은 결제로 보이는 것", 4)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(pad = 18.dp) {
                    Text("확정한 번호에서 ${num(total.toLong())}건을 기록했어요.\n같은 금액이 같은 시간(±${Engine.windowMin}분)에 찍힌 묶음이 ${qs?.size ?: 0}개 있어요.", fontSize = 15.sp, lineHeight = 23.sp)
                }
            }
            if (qs != null && qs.isEmpty()) item { Empty("모두 정리했어요") }
            byCombo.forEach { (combo, groups) ->
                item(key = combo) {
                    val a = always[combo] ?: true
                    Card(pad = 18.dp, border = C.yellow) {
                        Text(Engine.comboLabel(combo), fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp)
                        Text("이 조합으로 같은 금액이 ${groups.size}번 왔어요", fontSize = 14.sp, color = C.sub)
                        Spacer(Modifier.height(6.dp))
                        CheckLine(a, "앞으로 이 조합은 묻지 않고 합치기") { always[combo] = !a }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton("모두 따로", Modifier.weight(1f)) { vm.io { Engine.answerCombo(combo, false, false) } }
                            PrimaryButton("모두 합치기", Modifier.weight(1.3f)) { vm.io { Engine.answerCombo(combo, true, a) } }
                        }
                        Text(if (open == combo) "접기" else "하나씩 보고 고르기", fontSize = 14.sp, color = C.green, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).clickable { open = if (open == combo) null else combo }.padding(6.dp))
                    }
                }
                if (open == combo) groups.forEachIndexed { i, q ->
                    item(key = q.key) { MergeQuestion(vm, q, "묶음 ${i + 1}/${groups.size}") }
                }
            }
        }
        PrimaryButton(if (qs?.isEmpty() == true) "다음" else "남은 건 나중에 답하기", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { vm.step = 5 }
    }
}

@Composable
private fun DoneStep(vm: MainVm) {
    val ctx = LocalContext.current
    val tick = resumeTick()
    val noti = remember(tick) { Perms.notiAccess(ctx) }
    val info = load { Engine.db.allTx().size to Engine.questionCount() }
    val post = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) { if (!Perms.post(ctx) && android.os.Build.VERSION.SDK_INT >= 33) post.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(20.dp))
        Image(painterResource(R.drawable.hero_wallet), null, Modifier.size(130.dp).align(Alignment.CenterHorizontally))
        Text("준비됐어요", fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
        Card(pad = 18.dp) {
            StatLine("기록한 결제", "${num((info?.first ?: 0).toLong())}건")
            Divider(); StatLine("물어볼 것", "${info?.second ?: 0}개", if ((info?.second ?: 0) > 0) C.amber else C.ink)
        }
        Card(pad = 18.dp, border = if (noti) null else C.yellow) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.NotificationsActive, null, tint = if (noti) C.green else C.amber, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (noti) "앱 알림도 읽고 있어요" else "은행·카드 앱 알림도 읽을까요?", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("카드앱·은행앱·페이 알림에서 결제를 바로 기록하고, 문자와 같은 결제면 합칠지 물어봐요", fontSize = 13.sp, color = C.sub, lineHeight = 19.sp)
                }
            }
            if (!noti) {
                Spacer(Modifier.height(12.dp))
                PrimaryButton("알림 읽기 켜기", Modifier.fillMaxWidth()) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton("시작하기", Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            vm.finishOnboarding()
            if ((info?.second ?: 0) > 0) { vm.tab = 1; vm.histFilter = 3 }
        }
    }
}
