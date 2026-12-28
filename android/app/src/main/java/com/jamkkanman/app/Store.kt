package com.jamkkanman.app

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

/** 감지 서비스와 화면이 함께 쓰는 설정. 결제 기록은 웹앱의 IndexedDB에 있다. */
object Store {
    const val TARGETS = "targets"
    private const val PASS_MS = 10 * 60_000L

    data class Detected(val pkg: String, val name: String, val amount: Long?)

    /** 팝업이 떠 있는 동안의 감지 결과. */
    @Volatile var current: Detected? = null

    @Volatile private var passedUntil = 0L
    @Volatile private var passedPkg = ""

    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("app", Context.MODE_PRIVATE)

    fun targets(c: Context): Map<String, String> {
        val a = JSONArray(prefs(c).getString(TARGETS, "[]"))
        return (0 until a.length()).associate { i -> a.getJSONObject(i).let { it.getString("pkg") to it.getString("name") } }
    }

    /** "그래도 살래요"를 누르면 결제를 마칠 때까지 같은 앱에서는 다시 띄우지 않는다. */
    fun pass(pkg: String) { passedPkg = pkg; passedUntil = SystemClock.elapsedRealtime() + PASS_MS }
    fun passed(pkg: String) = pkg == passedPkg && SystemClock.elapsedRealtime() < passedUntil

    fun json(d: Detected?): String =
        if (d == null) "null" else JSONObject().put("pkg", d.pkg).put("name", d.name).put("amount", d.amount ?: JSONObject.NULL).toString()

    fun diagOn(c: Context) = prefs(c).getBoolean("diag", false)
    fun diagLog(c: Context): String = prefs(c).getString("diagLog", "")!!
    fun setDiag(c: Context, on: Boolean) = prefs(c).edit().putBoolean("diag", on).remove("diagLog").apply()

    private val payWord = Regex("결제|주문|구매|충전|구독|₩|\\d원|buy", RegexOption.IGNORE_CASE)
    fun addDiag(c: Context, pkg: String, items: List<Item>) {
        val old = diagLog(c).lines().filter { it.isNotEmpty() }
        val new = items.filter { it.text.length <= 30 && payWord.containsMatchIn(it.text) }
            .map { "$pkg ${if (it.button) "[버튼] " else ""}${it.text.replace('\n', ' ')}" }
        val all = (old + new).distinct().takeLast(80)
        if (all != old) prefs(c).edit().putString("diagLog", all.joinToString("\n")).apply()
    }
}
