package com.happyfamily.jichulnote

import android.provider.Settings
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.happyfamily.jichulnote.data.Db
import com.happyfamily.jichulnote.data.Sender
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.ui.AppRoot
import com.happyfamily.jichulnote.ui.JichulTheme
import com.happyfamily.jichulnote.ui.MainVm
import com.happyfamily.jichulnote.ui.Page
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 플레이 스토어용 1080x1920 스크린샷 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xxhdpi")
class StoreShotsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 스토어() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        Db.resetForTest(app); Engine.app = app
        app.getSharedPreferences("settings", 0).edit().clear().commit()
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "${app.packageName}/${app.packageName}.capture.NotiListener")
        Samples.seedMonth()
        listOf(
            Sender("sms:15447200", "SMS", "신한카드", "ON", 1240, 1204, "[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)11/28 12:31 스타벅스강남점", false),
            Sender("sms:01087654321", "SMS", "개인번호", "UNSURE", 96, 14, "관리비 245,000원 입금 부탁드려요", false),
        ).forEach { Engine.db.upsertSender(it) }
        val vm = MainVm(app)
        compose.setContent { JichulTheme { AppRoot(vm) {} } }
        fun shot(n: String) { repeat(8) { Thread.sleep(120); compose.waitForIdle() }; compose.onRoot().captureRoboImage("build/store/$n.png") }
        shot("01")
        compose.runOnIdle { vm.tab = 1; vm.histFilter = 3 }; shot("02")
        compose.runOnIdle { vm.pages.add(Page.MERGED) }; shot("03")
        compose.runOnIdle { vm.pages.clear(); vm.histFilter = 0; vm.expandedTx = Engine.db.allTx().last { it.merchant == "스타벅스강남점" }.id }; shot("04")
        compose.runOnIdle { vm.expandedTx = null; vm.tab = 2 }; shot("05")
        compose.runOnIdle { vm.onboarded = false; vm.step = 2 }; shot("06")
    }
}
