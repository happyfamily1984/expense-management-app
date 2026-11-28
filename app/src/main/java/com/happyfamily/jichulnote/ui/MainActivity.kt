package com.happyfamily.jichulnote.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val vm: MainVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent { JichulTheme { AppRoot(vm) { finish() } } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (i?.getStringExtra("tab") == "ask" && vm.onboarded) { vm.pages.clear(); vm.tab = 1; vm.histFilter = 3 }
    }
}

@Composable
fun AppRoot(vm: MainVm, exit: () -> Unit) {
    BackHandler { vm.back() }
    SoftBackground {
        if (!vm.onboarded) {
            Onboarding(vm)
        } else {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        when (vm.pages.lastOrNull()) {
                            Page.MERGED -> MergedScreen(vm)
                            Page.RULES -> RulesScreen(vm)
                            Page.MRULES -> MergeRulesScreen(vm)
                            Page.SENDERS -> SendersScreen(vm)
                            Page.APPS -> AppsScreen(vm)
                            null -> when (vm.tab) {
                                0 -> HomeScreen(vm)
                                1 -> HistoryScreen(vm)
                                2 -> AnalysisScreen(vm)
                                else -> SettingsScreen(vm)
                            }
                        }
                    }
                    if (vm.pages.isEmpty()) BottomBar(vm.tab) { vm.tab = it; vm.expandedTx = null }
                }
                if (vm.pages.isEmpty() && vm.tab <= 1 && vm.expandedTx == null && !(vm.tab == 1 && vm.histFilter == 3)) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 100.dp).navigationBarsPadding().size(62.dp)
                            .shadow(12.dp, CircleShape).clip(CircleShape).background(C.greenDark).clickable { vm.addSheet = AddDraft() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Add, "직접 추가", tint = Color.White, modifier = Modifier.size(32.dp)) }
                }
                SnackbarHost(vm.snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp)) { d ->
                    Snackbar(d, containerColor = C.ink, contentColor = Color.White, actionColor = C.yellow, shape = RoundedCornerShape(16.dp))
                }
            }
            vm.addSheet?.let { AddSheet(vm, it) }
        }
    }
    if (vm.showExit) {
        AlertDialog(
            onDismissRequest = { vm.showExit = false },
            title = { Text("앱을 종료하겠습니까?", fontWeight = FontWeight.Bold) },
            confirmButton = { TextButton({ vm.showExit = false; exit() }) { Text("예", color = C.green, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ vm.showExit = false }) { Text("아니오", color = C.sub) } },
            containerColor = Color.White,
        )
    }
}

@Composable
private fun BottomBar(tab: Int, onTab: (Int) -> Unit) {
    data class It(val label: String, val on: ImageVector, val off: ImageVector)
    val items = listOf(
        It("홈", Icons.Filled.Home, Icons.Outlined.Home), It("내역", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
        It("분석", Icons.Filled.BarChart, Icons.Outlined.BarChart), It("설정", Icons.Filled.Settings, Icons.Outlined.Settings),
    )
    Row(
        Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color.White).navigationBarsPadding().padding(top = 10.dp, bottom = 6.dp),
    ) {
        items.forEachIndexed { i, it ->
            val sel = i == tab
            Column(
                Modifier.weight(1f).clickable { onTab(i) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (sel) it.on else it.off, it.label, tint = if (sel) C.green else C.sub, modifier = Modifier.size(27.dp))
                Spacer(Modifier.height(3.dp))
                Text(it.label, fontSize = 13.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) C.green else C.sub)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(width = 44.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(if (sel) C.green else Color.Transparent))
            }
        }
    }
}
