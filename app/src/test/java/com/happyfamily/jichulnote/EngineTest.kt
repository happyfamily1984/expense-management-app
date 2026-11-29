package com.happyfamily.jichulnote

import androidx.test.core.app.ApplicationProvider
import com.happyfamily.jichulnote.Samples.at
import com.happyfamily.jichulnote.data.Db
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.engine.Q
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EngineTest {
    @Before fun setUp() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        Db.resetForTest(app); Engine.app = app
        app.getSharedPreferences("settings", 0).edit().clear().commit()
        Samples.senders()
    }

    @Test fun 같은결제_묻고_합치고_다음엔_자동() {
        Engine.ingest(Samples.shinhan(at(0, 12, 31, 4), "12,500", "스타벅스강남점"), live = true)
        Engine.ingest(Samples.solpay(at(0, 12, 31, 6), "12,500", "스타벅스"), live = true)
        val mq = Engine.mergeQuestions()
        assertEquals(1, mq.size)
        assertEquals("신한카드 문자 + 신한 SOL페이 알림", mq[0].comboLabel)
        Engine.answerMerge(mq[0].tx.id, true, "AUTO")
        assertEquals(1, Engine.db.allTx().size)
        val merged = Engine.db.allTx().first()
        assertEquals("MANUAL", merged.mergeState); assertEquals("스타벅스강남점", merged.merchant); assertEquals(2, Engine.db.rawsOfTx(merged.id).size)

        // 같은 조합 다음 결제 → 묻지 않고 자동으로 합침
        Engine.ingest(Samples.shinhan(at(0, 18, 2, 10), "8,000", "스타벅스역삼점"), live = true)
        Engine.ingest(Samples.solpay(at(0, 18, 2, 40), "8,000", "스타벅스"), live = true)
        assertTrue(Engine.mergeQuestions().isEmpty())
        val auto = Engine.db.mergedTx("AUTO")
        assertEquals(1, auto.size); assertEquals(8000L, auto[0].amount)
        assertEquals(1, Engine.mrules().first().hits)
    }

    @Test fun 잘못합친건_나누면_규칙은그대로_예외만() {
        Engine.db.setMRule("app:${Samples.SOLPAY}+sms:${Samples.SHINHAN}", "x", "AUTO")
        Engine.ingest(Samples.shinhan(at(0, 19, 2, 10), "3,000", "GS25역삼점"), live = true)
        Engine.ingest(Samples.solpay(at(0, 19, 2, 20), "3,000", "GS25"), live = true)
        val t = Engine.db.mergedTx("AUTO").single()
        val undo = Engine.split(t.id, setOf(Engine.db.rawsOfTx(t.id)[1].id))!!
        assertEquals(2, Engine.db.mergedTx("SPLIT").size)
        assertEquals("AUTO", Engine.mrules().single().mode)
        Engine.undoSplit(undo)
        assertEquals(1, Engine.db.allTx().size); assertEquals(2, Engine.db.rawsOfTx(t.id).size)
    }

    @Test fun 처음보는곳은_묻고_답은_규칙으로() {
        Engine.ingest(Samples.kb(at(1, 13, 10), "15,000", "고향손칼국수"), live = true)
        assertTrue(Engine.db.allTx().single().category == null || Engine.db.allTx().single().status == "OK")
        Engine.ingest(Samples.kb(at(1, 20, 10), "23,000", "달빛포차"), live = true)
        Engine.ingest(Samples.kb(at(2, 9, 0), "9,900", "모던하우스"), live = true)
        Engine.ingest(Samples.kb(at(3, 11, 0), "42,000", "해피필라테스"), live = true)
        Engine.ingest(Samples.kb(at(3, 15, 0), "7,000", "동네책방이음"), live = true)
        val cat = Engine.questions().filterIsInstance<Q.Cat>()
        assertEquals(listOf("동네책방이음"), cat.map { it.tx.merchant })
        Engine.answerCategory(cat[0].tx.id, "문화·여가", null, remember = true)
        Engine.ingest(Samples.kb(at(0, 15, 0), "12,000", "동네책방이음"), live = true)
        val again = Engine.db.allTx().last()
        assertEquals("OK", again.status); assertEquals("문화·여가", again.category)
        assertEquals("ASK", Engine.rules().single().origin)
    }

    @Test fun 결제대행사는_매번묻고_답은_제안으로() {
        Engine.ingest(Samples.samsung(at(0, 14, 5), "53,500", "(주)케이에스넷"), live = true)
        val q = Engine.questions().filterIsInstance<Q.Cat>().single()
        assertTrue(q.tx.pg)
        Engine.answerCategory(q.tx.id, "의료", "연세정형외과", remember = true)
        assertEquals("연세정형외과", Engine.db.txById(q.tx.id)!!.merchant)
        Engine.ingest(Samples.samsung(at(0, 16, 5), "51,000", "(주)케이에스넷"), live = true)
        val q2 = Engine.questions().filterIsInstance<Q.Cat>().single()
        assertEquals("의료", q2.tx.suggest)
    }

    @Test fun 새번호는_기록할지_먼저묻기() {
        val i = com.happyfamily.jichulnote.engine.Engine.Incoming("SMS", "15881000", null, "[Web발신]\n롯데카드(5678)승인 홍*동 7,200원 일시불 11/27 12:10 롯데리아강남점", at(1, 12, 10))
        assertNull(Engine.ingest(i, live = true))
        assertEquals(1, Engine.questions().filterIsInstance<Q.SenderQ>().size)
        Engine.answerSender("sms:15881000", true)
        assertEquals("롯데리아강남점", Engine.db.allTx().single().merchant)
        assertEquals(0, Engine.questions().filterIsInstance<Q.SenderQ>().size)
    }

    @Test fun 직접고친분류는_규칙으로_기록() {
        Engine.ingest(Samples.shinhan(at(0, 9, 0), "4,500", "메가커피역삼"), live = true)
        val t = Engine.db.allTx().single()
        val rid = Engine.editCategory(t.id, "식비")
        assertNotNull(rid); assertEquals("EDIT", Engine.rules().single().origin)
        Engine.ingest(Samples.shinhan(at(0, 15, 0), "5,000", "메가커피역삼"), live = true)
        assertEquals("식비", Engine.db.allTx().last().category)
    }

    @Test fun 중복수신은_한번만() {
        val i = Samples.shinhan(at(0, 9, 0), "4,500", "메가커피역삼")
        Engine.ingest(i, live = true); Engine.ingest(i, live = true)
        assertEquals(1, Engine.db.allTx().size)
    }

    @Test fun 오타난_이름은_내역과_규칙까지_한번에_고침() {
        Engine.ingest(Samples.samsung(at(1, 22, 27), "9,000", "(주)케이에스넷"), live = true)
        val q = Engine.questions().filterIsInstance<Q.Cat>().single()
        Engine.answerCategory(q.tx.id, "교통", "쥬유비", remember = true)
        Engine.ingest(Samples.samsung(at(0, 9, 10), "9,500", "(주)케이에스넷"), live = true)
        val q2 = Engine.questions().filterIsInstance<Q.Cat>().single()
        assertEquals("쥬유비", Engine.suggestName(q2.tx))
        Engine.answerCategory(q2.tx.id, "교통", "쥬유비", remember = true)
        val why = Engine.explain(Engine.db.txById(q.tx.id)!!)
        assertEquals("쥬유비", why.rule?.merchant)
        assertTrue(why.sources.single().contains(Samples.SAMSUNG))
        assertEquals(2 to 1, Engine.renameScope("쥬유비"))
        assertEquals(2, Engine.renameMerchantAll("쥬유비", "주유비"))
        assertEquals(listOf("주유비", "주유비"), Engine.db.allTx().map { it.merchant })
        assertEquals("주유비", Engine.rules().single().merchant)
        Engine.ingest(Samples.samsung(at(0, 19, 10), "9,200", "(주)케이에스넷"), live = true)
        assertEquals("주유비", Engine.suggestName(Engine.questions().filterIsInstance<Q.Cat>().single().tx))
    }

    @Test fun 답한_가게이름은_다음에도_그이름으로() {
        Engine.ingest(Samples.kb(at(1, 13, 10), "15,000", "고향손칼국수"), live = true)
        Engine.ingest(Samples.kb(at(1, 14, 10), "8,000", "에이스상사"), live = true)
        val q = Engine.questions().filterIsInstance<Q.Cat>().first { it.tx.merchant == "에이스상사" }
        Engine.answerCategory(q.tx.id, "생활", "철물점", remember = true)
        Engine.ingest(Samples.kb(at(0, 10, 0), "3,000", "에이스상사"), live = true)
        assertEquals("철물점", Engine.db.allTx().last().merchant)
        val r = Engine.rules().single()
        Engine.renameRule(r, "동네철물점")
        assertEquals(listOf("동네철물점", "동네철물점"), Engine.db.allTx().filter { it.category == "생활" }.map { it.merchant })
    }

    @Test fun 이름을_지우면_문자에_온_이름으로() {
        Engine.ingest(Samples.kb(at(1, 14, 10), "8,000", "에이스상사"), live = true)
        Engine.ingest(Samples.kb(at(1, 15, 10), "5,000", "에이스상사"), live = true)
        val q = Engine.questions().filterIsInstance<Q.Cat>().single()
        Engine.answerCategory(q.tx.id, "생활", "쳘물점", remember = true)
        assertEquals(listOf("쳘물점", "쳘물점"), Engine.db.allTx().map { it.merchant })
        assertEquals(2, Engine.clearRuleName(Engine.rules().single()))
        assertEquals(listOf("에이스상사", "에이스상사"), Engine.db.allTx().map { it.merchant })
        assertNull(Engine.rules().single().merchant)
        Engine.ingest(Samples.kb(at(0, 10, 0), "3,000", "에이스상사"), live = true)
        val last = Engine.db.allTx().last()
        assertEquals("에이스상사", last.merchant); assertEquals("생활", last.category)
    }
}
