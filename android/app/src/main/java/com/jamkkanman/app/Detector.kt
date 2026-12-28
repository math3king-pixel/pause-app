package com.jamkkanman.app

/** 화면에서 읽은 글자 하나. [button]은 누를 수 있는 것인지. */
data class Item(val text: String, val button: Boolean)

/** 결제 화면을 찾았다. 금액을 못 읽으면 [amount]는 null. */
data class Hit(val amount: Long?)

/** 글자만 보고 결제 직전인지 판단한다. 안드로이드 기능을 쓰지 않아 PC에서 테스트할 수 있다. */
object Detector {
    const val PLAY = "com.android.vending"

    private val won = Regex("""(?:₩|￦)\s*(\d[\d,]*)|(\d[\d,]*)\s*원""")
    // "12,900원 결제하기", "동의하고 결제하기"
    private val payButton = Regex(""".{0,20}결제하기(\d[\d,]*원)?""")
    // "12,900원 배달 주문하기"처럼 금액이 붙은 주문·구매 버튼
    private val orderButton = Regex(""".{0,6}\d[\d,]*원.{0,6}(주문|구매)하기""")
    // 누르는 즉시 결제되는 버튼. "원탭결제", "토스페이로 결제"
    private val oneTap = Regex(""".{0,20}(원탭|원터치|원클릭)(으로|로)?(결제|구매|충전)(하기)?(\d[\d,]*원)?|.{0,14}(토스|페이|카드|휴대폰)(으로|로)(바로)?(결제|구매|충전)(하기)?(\d[\d,]*원)?""")

    // 웹툰 앱의 쿠키·캐시 충전 화면. 가격을 누르면 바로 결제될 수 있어 화면이 보일 때 띄운다.
    private val webtoons = setOf("com.nhn.android.webtoon", "com.kakao.page", "net.daum.android.webtoon")
    private val coin = Regex("쿠키|캐시")
    private val priceButton = Regex(""".{0,20}(\d[\d,]*원|[₩￦]\d[\d,]*)((바로)?(결제|구매|충전)(하기)?)?""")

    private val clickWords = Regex(""".{0,20}(결제하기|주문하기|구매하기|바로구매|즉시구매|충전하기|원탭결제|원터치결제|원클릭결제)""")
    private val playButton = Regex("""(1번탭하여구매|한번탭하여구매|구매|구매하기|정기결제|구독|1-tapbuy|buy|subscribe)""", RegexOption.IGNORE_CASE)
    private val totalLabel = Regex(""".{0,6}(결제|주문)(예정)?금액.{0,3}""")
    private val space = Regex("""\s+""")

    fun screen(pkg: String, items: List<Item>): Hit? {
        val flat = items.map { it.text.replace(space, "") }
        if (pkg == PLAY) {
            val price = items.firstNotNullOfOrNull { amountIn(it.text) } ?: return null
            return if (items.indices.any { items[it].button && playButton.matches(flat[it]) }) Hit(price) else null
        }
        val i = items.indices.firstOrNull { items[it].button && (payButton.matches(flat[it]) || orderButton.matches(flat[it]) || oneTap.matches(flat[it])) }
            ?: return if (pkg in webtoons) coinShop(items, flat) else null
        return Hit(amountIn(items[i].text) ?: total(items, flat))
    }

    private fun coinShop(items: List<Item>, flat: List<String>): Hit? {
        if (flat.none { coin.containsMatchIn(it) }) return null
        val prices = items.indices.filter { items[it].button && priceButton.matches(flat[it]) }
        val payNow = prices.any { Regex("결제|구매|충전").containsMatchIn(flat[it]) }
        // 가격 버튼이 여러 개면 무엇을 살지 아직 모르므로 금액은 비워 둔다.
        return if (payNow || prices.size >= 2) Hit(prices.map { amountIn(items[it].text) }.distinct().singleOrNull()) else null
    }

    fun clicked(text: String): Hit? =
        if (clickWords.matches(text.replace(space, ""))) Hit(amountIn(text)) else null

    /** "총 결제금액" 옆이나 바로 뒤에 있는 금액. */
    private fun total(items: List<Item>, flat: List<String>): Long? {
        for (i in flat.indices) {
            val m = Regex("""(결제|주문)(예정)?금액""").find(flat[i]) ?: continue
            amountIn(flat[i].substring(m.range.last + 1))?.let { return it }
            if (!totalLabel.matches(flat[i])) continue
            for (j in i + 1..minOf(i + 3, flat.lastIndex)) amountIn(items[j].text)?.let { return it }
        }
        return null
    }

    fun amountIn(text: String): Long? = won.find(text)?.let { m ->
        (m.groupValues[1] + m.groupValues[2]).replace(",", "").toLongOrNull()?.takeIf { it in 1..99_999_999 }
    }
}
