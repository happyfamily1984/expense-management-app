package com.happyfamily.jichulnote

import com.happyfamily.jichulnote.parse.Categories
import com.happyfamily.jichulnote.parse.ParseResult
import com.happyfamily.jichulnote.parse.Parser
import com.happyfamily.jichulnote.parse.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ParserTest {
    private val now = Calendar.getInstance().apply { set(2026, 10, 28, 15, 0, 0) }.timeInMillis

    private fun tx(s: String) = (Parser.parse(s, now) as? ParseResult.Tx)?.p ?: error("거래 아님: ${Parser.parse(s, now)}")

    @Test fun 신한카드_한줄() {
        val p = tx("[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)11/28 12:31 스타벅스강남점 누적1,234,560원")
        assertEquals(12500L, p.amount); assertEquals(TxType.OUT, p.type)
        assertEquals("스타벅스강남점", p.merchant); assertEquals("신한카드 1234", p.method)
        assertEquals("카페·간식", Categories.guess(p.merchant, p.type))
    }

    @Test fun 국민카드_여러줄() {
        val p = tx("[Web발신]\nKB국민카드1*2*승인\n홍*동님\n8,900원 일시불\n11/28 08:12\nGS25역삼점\n누적1,234,000원")
        assertEquals(8900L, p.amount); assertEquals("GS25역삼점", p.merchant); assertEquals("KB국민카드", p.method)
        assertEquals("편의점·마트", Categories.guess(p.merchant, p.type))
    }

    @Test fun 결제대행사() {
        val p = tx("삼성1234승인 홍*동 53,500원 일시불 11/28 14:05 (주)케이에스넷")
        assertEquals(53500L, p.amount); assertTrue(p.pg); assertEquals("삼성카드 1234", p.method); assertEquals("(주)케이에스넷", p.merchant)
    }

    @Test fun 승인취소() {
        val p = tx("[Web발신]\n신한카드(1234)승인취소 홍*동 12,500원 11/28 13:00 스타벅스강남점")
        assertEquals(TxType.REFUND, p.type); assertEquals("스타벅스강남점", p.merchant)
    }

    @Test fun 은행출금_원없음() {
        val p = tx("[Web발신]\n신한 11/28 09:15\n110-***-123456\n출금 35,000\n잔액 1,200,000\n김민수")
        assertEquals(35000L, p.amount); assertEquals(TxType.OUT, p.type); assertEquals("김민수", p.merchant)
    }

    @Test fun 토스_송금알림() {
        val p = tx("토스\n김민수님에게 35,000원을 보냈어요")
        assertEquals(35000L, p.amount); assertEquals(TxType.OUT, p.type); assertEquals("김민수", p.merchant)
    }

    @Test fun 카드앱_알림() {
        val p = tx("KB국민카드\n홍*동님 12,500원 승인 스타벅스")
        assertEquals("스타벅스", p.merchant)
    }

    @Test fun 급여입금() {
        val p = tx("[Web발신]\n토스뱅크 입금 3,200,000원\n(주)해피컴퍼니 급여")
        assertEquals(TxType.IN, p.type); assertEquals("급여", Categories.guess(p.merchant, p.type))
    }

    @Test fun 롯데리아는_롯데카드로_자르지않음() {
        val p = tx("[Web발신]\n롯데카드(5678)승인 홍*동 7,200원 일시불 11/27 12:10 롯데리아강남점")
        assertEquals("롯데리아강남점", p.merchant); assertEquals("롯데카드 5678", p.method)
        assertEquals("식비", Categories.guess(p.merchant, p.type))
    }

    @Test fun 기록안함() {
        assertTrue(Parser.parse("[Web발신]\n[신한카드] 인증번호 [123456]를 입력해주세요", now) is ParseResult.Ignore)
        assertTrue(Parser.parse("[Web발신]\n[현대카드] 11월 청구금액 382,100원 결제일 12/14", now) is ParseResult.Ignore)
        assertTrue(Parser.parse("(광고)[쿠팡] 최대 50% 할인 무료수신거부 0801234567", now) is ParseResult.Ignore)
        assertTrue(Parser.parse("엄마 오늘 저녁 먹고 가?", now) is ParseResult.NotTx)
    }

    @Test fun 해외결제는_질문() {
        assertTrue(Parser.parse("[Web발신]\n신한카드(1234)승인 홍*동 USD 12.50 11/28 03:12 AMAZON", now) is ParseResult.Unsure)
    }
}
