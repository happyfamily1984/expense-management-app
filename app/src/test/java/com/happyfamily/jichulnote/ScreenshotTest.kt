package com.happyfamily.jichulnote

import android.provider.Settings
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.happyfamily.jichulnote.Samples.at
import com.happyfamily.jichulnote.data.Db
import com.happyfamily.jichulnote.data.Sender
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.ui.AppRoot
import com.happyfamily.jichulnote.ui.JichulTheme
import com.happyfamily.jichulnote.ui.MainVm
import com.happyfamily.jichulnote.ui.Page
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h880dp-xhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before fun setUp() {
        Db.resetForTest(app); Engine.app = app
        app.getSharedPreferences("settings", 0).edit().clear().commit()
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "${app.packageName}/${app.packageName}.capture.NotiListener")
    }

    private fun settle() { repeat(8) { Thread.sleep(120); compose.waitForIdle() } }
    private fun shot(name: String) { settle(); compose.onRoot().captureRoboImage("build/screens/$name.png") }

    @Test fun 평소화면() {
        Samples.seedMonth()
        val vm = MainVm(app)
        compose.setContent { JichulTheme { AppRoot(vm) {} } }
        shot("01-home")
        compose.runOnIdle { vm.tab = 1; vm.histFilter = 3 }; shot("02-questions")
        compose.runOnIdle {
            vm.histFilter = 0
            vm.expandedTx = Engine.db.allTx().last { it.merchant == "스타벅스강남점" }.id
        }; shot("03-history-edit")
        compose.runOnIdle { vm.expandedTx = null; vm.tab = 2 }; shot("04-analysis")
        compose.runOnIdle { vm.pages.add(Page.MERGED) }; shot("05-merged")
        compose.runOnIdle { vm.pages.clear(); vm.tab = 3 }; shot("06-settings")
        compose.runOnIdle { vm.pages.add(Page.RULES) }; shot("07-rules")
    }

    @Test fun 처음시작() {
        val db = Engine.db
        listOf(
            Sender("sms:15447200", "SMS", "신한카드", "ON", 1240, 1204, "[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)11/28 12:31 스타벅스강남점", false),
            Sender("sms:15881688", "SMS", "KB국민카드", "ON", 880, 866, "[Web발신]\nKB국민카드1*2*승인 홍*동님 8,900원 일시불 11/28 08:12 GS25역삼점", false),
            Sender("sms:15888900", "SMS", "삼성카드", "ON", 530, 512, "삼성1234승인 홍*동 53,500원 일시불 11/28 14:05 (주)케이에스넷", false),
            Sender("sms:15778000", "SMS", "신한은행", "ON", 310, 288, "[Web발신]\n신한 11/27 09:15 출금 35,000 잔액 1,200,000 김민수", false),
            Sender("sms:01087654321", "SMS", "개인번호", "UNSURE", 96, 14, "관리비 245,000원 입금 부탁드려요", false),
            Sender("sms:16449999", "SMS", null, "UNSURE", 24, 12, "[Web발신] 11월 이용하신 182,100원 결제가 완료되었습니다", false),
            Sender("sms:16661111", "SMS", null, "OFF", 210, 0, "[Web발신] 인증번호 [482913]", false),
        ).forEach { db.upsertSender(it) }
        val vm = MainVm(app)
        vm.onboarded = false; vm.step = 2
        compose.setContent { JichulTheme { AppRoot(vm) {} } }
        shot("00b-senders")

        // 4단계: 같은 결제 묶음
        Samples.senders()
        for (d in 1..9) {
            Engine.ingest(Samples.kb(at(d, 12, 10, 5), "${d * 1000 + 4500}".let { "%,d".format(it.toInt()) }, "메가커피역삼"), false)
            Engine.ingest(Engine.Incoming("SMS", Samples.BANK, "신한은행", "[Web발신]\n신한 ${"%02d/%02d".format(11, 28 - d)} 12:10\n110-***-123456\n체크카드 출금 ${"%,d".format(d * 1000 + 4500)}\n잔액 1,200,000\n메가커피", at(d, 12, 10, 40)), false)
        }
        compose.runOnIdle { vm.step = 4 }
        shot("00c-dedupe")
        compose.runOnIdle { vm.step = 0 }
        shot("00a-welcome")
    }
}
