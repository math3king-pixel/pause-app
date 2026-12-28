package com.jamkkanman.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** 모든 앱에서(사용자가 끈 앱은 빼고) 결제 화면을 알아채고 [PauseActivity]를 띄운다. */
class PayWatchService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val handler = Handler(Looper.getMainLooper())
    private var off = emptySet<String>()
    private var home = ""
    private val launchable = HashMap<String, Boolean>()
    private var launchedAt = 0L
    private var lastApp = ""
    private var lastAppAt = 0L
    private var scanQueued = false
    private val scan = Runnable { scanQueued = false; scanScreen() }

    override fun onServiceConnected() {
        Store.prefs(this).registerOnSharedPreferenceChangeListener(this)
        off = Store.off(this)
        home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName.orEmpty()
    }

    override fun onDestroy() {
        Store.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        handler.removeCallbacks(scan)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == Store.OFF) off = Store.off(this)
    }

    /** 볼 필요가 있는 앱인지. 이 앱, 홈 화면, 폰 설정, 키보드 같은 것은 읽지 않는다. */
    private fun watched(pkg: String) = pkg != packageName && pkg != home && pkg != "com.android.settings" && pkg !in off &&
        launchable.getOrPut(pkg) { packageManager.getLaunchIntentForPackage(pkg) != null }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg == home) lastApp = ""
        if (!watched(pkg)) return
        if (pkg != Detector.PLAY) { lastApp = pkg; lastAppAt = SystemClock.elapsedRealtime() }
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && pkg != Detector.PLAY) {
            val text = e.text.joinToString(" ").ifBlank { e.contentDescription?.toString().orEmpty() }
            Detector.clicked(text)?.let { return show(pkg, it) }
        }
        // 화면이 계속 바뀌어도 0.4초에 한 번만 훑어 배터리를 아낀다.
        if (!scanQueued) { scanQueued = true; handler.postDelayed(scan, 400) }
    }

    private fun scanScreen() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (!watched(pkg)) return
        val items = ArrayList<Item>()
        read(root, 0, items, intArrayOf(0))
        if (Store.diagOn(this)) Store.addDiag(this, pkg, items)
        Detector.screen(pkg, items)?.let { show(pkg, it) }
    }

    /** [near]: 누를 수 있는 부모까지 남은 단계. 버튼 안의 글자도 버튼으로 본다. */
    private fun read(n: AccessibilityNodeInfo, near: Int, out: MutableList<Item>, seen: IntArray) {
        if (seen[0]++ > 2000 || !n.isVisibleToUser) return
        val left = if (n.isClickable || n.className?.endsWith("Button") == true) 3 else near
        val text = n.text?.toString()?.ifBlank { null } ?: n.contentDescription?.toString()
        if (!text.isNullOrBlank() && !n.isEditable && !n.isPassword) out += Item(text.trim(), left > 0)
        for (i in 0 until n.childCount) n.getChild(i)?.let { read(it, left - 1, out, seen) }
    }

    private fun show(pkg: String, hit: Hit) {
        val now = SystemClock.elapsedRealtime()
        // 구글플레이 결제창이면 그 창을 연 게임이나 웹툰 앱의 결제로 본다.
        val owner = if (pkg == Detector.PLAY) opener(now) else pkg
        if (Store.current != null || now - launchedAt < 1500 || Store.passed(owner) || Store.passed(pkg) || owner in off) return
        launchedAt = now
        Store.current = describe(owner, hit.amount)
        startActivity(Intent(this, PauseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    private fun opener(now: Long): String =
        windows.firstNotNullOfOrNull { w -> w.root?.packageName?.toString()?.takeIf { it != Detector.PLAY && (watched(it) || it in off) } }
            ?: lastApp.takeIf { it.isNotEmpty() && now - lastAppAt < 5 * 60_000 }
            ?: Detector.PLAY

    private fun describe(pkg: String, amount: Long?): Store.Detected {
        val info = runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull()
        return Store.Detected(pkg, info?.loadLabel(packageManager)?.toString() ?: pkg, info?.category == ApplicationInfo.CATEGORY_GAME, amount)
    }
}
