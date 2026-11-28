package com.happyfamily.jichulnote.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.parse.Categories

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSheet(vm: MainVm, d: AddDraft) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(d.type) }
    var amount by remember { mutableStateOf(d.amount) }
    var merchant by remember { mutableStateOf(d.merchant) }
    var cat by remember { mutableStateOf<String?>(null) }
    var memo by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = { vm.addSheet = null }, sheetState = state, containerColor = androidx.compose.ui.graphics.Color.White) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (d.rawId != null) "문자 내용으로 직접 입력" else "직접 추가", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            d.rawText?.let { RawBox(it) }
            Segments(listOf("지출", "수입"), if (type == "OUT") 0 else 1) { type = if (it == 0) "OUT" else "IN"; cat = null }
            val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.green, cursorColor = C.green, focusedLabelColor = C.green)
            OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() } }, label = { Text("금액(원)") }, singleLine = true, colors = colors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(merchant, { merchant = it }, label = { Text(if (type == "OUT") "가게" else "보낸 곳") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (type == "OUT") Categories.EXPENSE else Categories.INCOME).forEach { c -> CatPill(c, c == cat) { cat = c } }
            }
            OutlinedTextField(memo, { memo = it }, label = { Text("메모(선택)") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
            val a = amount.toLongOrNull() ?: 0
            PrimaryButton("저장", Modifier.fillMaxWidth(), enabled = a > 0 && cat != null) {
                val ts = d.rawId?.let { Engine.db.raw(it)?.ts } ?: System.currentTimeMillis()
                vm.io { Engine.addManual(ts, a, type, merchant.trim().ifEmpty { null }, cat, memo.trim().ifEmpty { null }, d.rawId) }
                vm.addSheet = null
                vm.toast("저장했어요")
            }
        }
    }
}
