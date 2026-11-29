package com.happyfamily.jichulnote.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.happyfamily.jichulnote.engine.Engine
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun resumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    return tick
}

@Composable
fun SettingRow(title: String, sub: String? = null, right: @Composable (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, fontSize = 13.sp, color = C.mute, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        if (right != null) right() else if (onClick != null) Icon(Icons.Outlined.ChevronRight, null, tint = C.mute)
    }
}

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) =
    Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.green, checkedThumbColor = Color.White, uncheckedTrackColor = Color(0xFFD5DDD8), uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White))

@Composable
fun GroupLabel(t: String) = Text(t, fontSize = 13.sp, color = C.mute, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))

@Composable
fun SettingsScreen(vm: MainVm) {
    val ctx = LocalContext.current
    val tick = resumeTick()
    val noti = remember(tick) { Perms.notiAccess(ctx) }
    var sms by remember(tick) { mutableStateOf(Perms.sms(ctx)) }
    var post by remember(tick) { mutableStateOf(Perms.post(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { sms = Perms.sms(ctx); post = Perms.post(ctx) }
    val counts = load { listOf(Engine.db.senders("SMS").count { it.state == "ON" }, Engine.db.senders("APP").count { it.state == "ON" }, Engine.rules().size, Engine.mrules().size) }
    var editingBudget by remember { mutableStateOf(false) }
    var window by remember { mutableIntStateOf(Engine.windowMin) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.io {
            val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)
            val sb = StringBuilder("﻿날짜,구분,금액,가게,분류,결제수단,메모\n")
            Engine.db.allTx().filter { it.mergeWith == null }.forEach { t ->
                fun q(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
                sb.append(listOf(f.format(t.ts), when (t.type) { "OUT" -> "지출"; "IN" -> "수입"; else -> "환불" }, t.amount.toString(), q(t.merchant), q(t.category), q(t.method), q(t.memo)).joinToString(",")).append('\n')
            }
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray()) }
            vm.toast("내보냈어요")
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
        ScreenHeader("설정")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Card(pad = 18.dp) {
                GroupLabel("자동 수집")
                if (!Engine.full) {
                    SettingRow("기본판 사용 중", "전체판으로 업데이트하면 문자·은행 앱 알림 자동 기록이 켜져요")
                    Divider()
                    SettingRow("질문 알림", "애매한 결제를 알림으로 바로 물어봐요", { Toggle(post) { if (!post) permLauncher.launch(Perms.runtime) else openAppSettings(ctx) } })
                } else {
                SettingRow("알림 읽기 권한", "은행·카드·페이 앱 알림에서 내역을 가져와요", { Toggle(noti) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }) {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                Divider()
                SettingRow("문자 읽기 권한", "카드 승인 문자 · 지난 문자 불러오기", { Toggle(sms) { if (!sms) permLauncher.launch(Perms.runtime) else openAppSettings(ctx) } })
                Divider()
                SettingRow("질문 알림", "애매한 결제를 알림으로 바로 물어봐요", { Toggle(post) { if (!post) permLauncher.launch(Perms.runtime) else openAppSettings(ctx) } })
                Divider()
                SettingRow("지난 문자 다시 불러오기", "번호 확인부터 다시 해요. 이미 기록한 건 중복되지 않아요", {
                    Text("실행", color = C.green, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(C.greenSoft).padding(horizontal = 14.dp, vertical = 7.dp))
                }) { vm.restartOnboarding(); vm.step = 1; vm.startSurvey() }
                }
            }
            Card(pad = 18.dp) {
                GroupLabel("수집 대상")
                SettingRow("문자 번호", "${counts?.get(0) ?: 0}개 번호를 기록 중", onClick = { vm.pages.add(Page.SENDERS) })
                Divider()
                SettingRow("수집할 앱", "${counts?.get(1) ?: 0}개 앱을 기록 중", onClick = { vm.pages.add(Page.APPS) })
            }
            Card(pad = 18.dp) {
                GroupLabel("기록 규칙")
                SettingRow("내가 알려준 답", "규칙 ${counts?.get(2) ?: 0}개 · 질문에 답하거나 직접 고친 내용", onClick = { vm.pages.add(Page.RULES) })
                Divider()
                SettingRow("합치기 규칙", "${counts?.get(3) ?: 0}개 조합 · 자동으로 합칠지, 매번 물을지", onClick = { vm.pages.add(Page.MRULES) })
                Divider()
                SettingRow("합친 기록", "자동으로 합친 건 확인하고 나누기", onClick = { vm.pages.add(Page.MERGED) })
                Divider()
                Column(Modifier.padding(vertical = 12.dp)) {
                    Text("같은 결제로 볼 시간", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("금액이 같고 이 시간 안에 온 문자·알림을 같은 결제 후보로 봐요", fontSize = 13.sp, color = C.mute)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 5, 10).forEach { m -> Pill("${m}분", window == m) { window = m; Engine.windowMin = m } }
                    }
                }
            }
            Card(pad = 18.dp) {
                GroupLabel("예산 · 데이터")
                InlineField(Icons.Outlined.ChevronRight, "월 예산", if (Engine.budget > 0) won(Engine.budget) else "탭해서 입력", editingBudget, KeyboardType.Number,
                    if (Engine.budget > 0) Engine.budget.toString() else "", { editingBudget = true }) { v ->
                    editingBudget = false; Engine.budget = v.filter { it.isDigit() }.toLongOrNull() ?: 0
                }
                Divider()
                SettingRow("엑셀(CSV)로 내보내기", "모든 내역을 파일로 저장해요", onClick = { export.launch("지출노트_내역.csv") })
            }
            Text("모든 내역은 이 기기에만 저장되며 외부로 전송되지 않아요", fontSize = 13.sp, color = C.mute, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            Text("지출노트 1.0.0", fontSize = 12.sp, color = C.mute, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

fun openAppSettings(ctx: android.content.Context) {
    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)))
}
