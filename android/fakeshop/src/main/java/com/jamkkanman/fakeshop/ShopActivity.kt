package com.jamkkanman.fakeshop

import android.app.Activity
import android.os.Bundle
import android.webkit.WebView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** 팝업이 제때 뜨는지 가상 폰에서 시험하려고 만든 가짜 가게. 폰에는 깔지 않는다. */
class ShopActivity : Activity() {
    override fun onCreate(state: Bundle?) { super.onCreate(state); menu() }

    // 결제 화면에서 뒤로 가면 첫 화면으로.
    private var inside = false
    @Deprecated("시험용")
    override fun onBackPressed() { if (inside) menu() else finish() }

    private fun page(vararg texts: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(40, 400, 40, 40)
        texts.forEach { t -> addView(TextView(context).apply { text = t }) }
        setContentView(this)
    }
    private fun LinearLayout.button(t: String, go: () -> Unit) =
        addView(Button(context).apply { text = t; setOnClickListener { go() } })

    private fun menu() = page("떡볶이 12,900원", "결제하기 전에 주소를 확인하세요").run {
        inside = false
        button("장바구니") { inside = true; cart() }
        button("구매하기") {}
        button("웹 결제") { inside = true; web() }
    }
    private fun cart() = page("주문 금액", "12,900원", "배달비", "3,000원").run { button("15,900원 결제하기") { page("결제 완료") } }
    private fun web() = setContentView(WebView(this).apply {
        loadData("<meta charset=utf-8><body style='padding-top:200px'><p>총 결제금액</p><b>27,500원</b><p><button>결제하기</button>", "text/html; charset=utf-8", null)
    })
}
