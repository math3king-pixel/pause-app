package com.jamkkanman.app

import org.junit.Assert.*
import org.junit.Test

class DetectorTest {
    private fun b(t: String) = Item(t, true)
    private fun t(t: String) = Item(t, false)
    private fun screen(vararg i: Item) = Detector.screen("shop", i.toList())

    @Test fun payButtons() {
        assertEquals(Hit(12900), screen(b("12,900원 결제하기")))
        assertEquals(Hit(12900), screen(b("결제하기 12,900원")))
        assertEquals(Hit(23000), screen(b("23,000원 배달 주문하기")))
        assertEquals(Hit(null), screen(b("동의하고 결제하기")))
    }

    @Test fun totalNearLabel() {
        assertEquals(Hit(15000), screen(t("상품금액"), t("18,000원"), t("총 결제금액"), t("15,000원"), b("결제하기")))
        assertEquals(Hit(15000), screen(t("총 결제금액 15,000원"), b("결제하기")))
    }

    @Test fun browsingIsNotPaying() {
        assertNull(screen(t("결제하기 전에 꼭 확인하세요"), b("장바구니 담기"), b("12,900원 담기"), t("12,900원")))
        assertNull(screen(t("결제하기"))) // 누를 수 없는 안내 글
        assertNull(screen(b("결제"), b("결제내역"), b("구독하기"), b("구매하기"), b("주문하기")))
        assertNull(screen(b("결제하기 버튼을 누르면 이용약관에 동의하는 것으로 봅니다")))
    }

    @Test fun clicks() {
        assertEquals(Hit(null), Detector.clicked("구매하기"))
        assertEquals(Hit(9900), Detector.clicked("9,900원 바로 구매"))
        assertNull(Detector.clicked("구독하기"))
        assertNull(Detector.clicked("주문내역"))
    }

    @Test fun oneTapPay() {
        assertEquals(Hit(null), screen(b("원탭결제")))
        assertEquals(Hit(1200), screen(b("1,200원 원탭 결제")))
        assertEquals(Hit(null), screen(b("토스페이로 결제")))
        assertEquals(Hit(1200), screen(b("토스로 1초만에"), t("결제금액"), t("1,200원"), b("원탭으로 결제하기")))
        assertNull(screen(b("원탭결제 설정"), b("원탭결제 안내"), b("토스페이"), b("12,000원 결제"))) // 설정 메뉴와 결제 내역
    }

    @Test fun webtoonCoinShop() {
        fun webtoon(vararg i: Item) = Detector.screen("com.nhn.android.webtoon", i.toList())
        assertEquals(Hit(null), webtoon(t("쿠키 충전"), b("쿠키 10개"), b("1,200원"), b("쿠키 50개"), b("6,000원")))
        assertEquals(Hit(1200), webtoon(t("쿠키 10개"), b("1,200원 결제")))
        assertNull(webtoon(t("쿠키 3개 보유"), b("쿠키 2개로 보기"), b("다음화")))
        assertNull(screen(t("쿠키 만들기 세트"), b("1,200원"), b("6,000원"))) // 쇼핑 앱 상품 목록
    }

    @Test fun playSheet() {
        assertEquals(Hit(33000), Detector.screen(Detector.PLAY, listOf(t("보석 330개"), t("₩33,000"), b("1번 탭하여 구매"))))
        assertNull(Detector.screen(Detector.PLAY, listOf(t("무료 앱"), b("설치"))))
        assertNull(Detector.screen(Detector.PLAY, listOf(t("₩33,000"), b("업데이트"))))
    }
}
