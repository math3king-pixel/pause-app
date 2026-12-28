package com.jamkkanman.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** 고른 앱의 결제 화면을 알아채고 [PauseActivity]를 띄운다. */
class PayWatchService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {
    private val handler = Handler(Looper.getMainLooper())
    private var targets = emptyMap<String, String>()
    private var launchedAt = 0L
    private var lastApp = ""
    private var lastAppAt = 0L
    private var scanQueued = false
    private val scan = Runnable { scanQueued = false; scanScreen() }

    override fun onServiceConnected() {
        Store.prefs(this).registerOnSharedPreferenceChangeListener(this)
        applyTargets()
    }

    override fun onDestroy() {
        Store.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        handler.removeCallbacks(scan)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == Store.TARGETS) applyTargets()
    }

    private fun applyTargets() {
        targets = Store.targets(this)
        // 비워 두면 모든 앱의 화면이 들어오므로, 고른 앱이 없을 때는 이 앱만 지정한다.
        serviceInfo = serviceInfo?.apply { packageNames = (targets.keys + packageName).toTypedArray() } ?: return
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg !in targets) return
        if (pkg != Detector.PLAY) { lastApp = pkg; lastAppAt = SystemClock.elapsedRealtime() }
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && pkg != Detector.PLAY) {
            val text = e.text.joinToString(" ").ifBlank { e.contentDescription?.toString().orEmpty() }
            Detector.clicked(text)?.let { return show(pkg, it) }
        }
        // 화면이 계속 바뀌어도 0.3초에 한 번만 훑는다.
        if (!scanQueued) { scanQueued = true; handler.postDelayed(scan, 300) }
    }

    private fun scanScreen() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg !in targets) return
        val items = ArrayList<Item>()
        read(root, 0, items, intArrayOf(0))
        if (Store.diagOn(this)) Store.addDiag(this, pkg, items)
        Detector.screen(pkg, items)?.let { show(pkg, it) }
    }

    /** [near]: 누를 수 있는 부모까지 남은 단계. 버튼 안의 글자도 버튼으로 본다. */
    private fun read(n: AccessibilityNodeInfo, near: Int, out: MutableList<Item>, seen: IntArray) {
        if (seen[0]++ > 3000 || !n.isVisibleToUser) return
        val left = if (n.isClickable || n.className?.endsWith("Button") == true) 3 else near
        val text = n.text?.toString()?.ifBlank { null } ?: n.contentDescription?.toString()
        if (!text.isNullOrBlank() && !n.isEditable && !n.isPassword) out += Item(text.trim(), left > 0)
        for (i in 0 until n.childCount) n.getChild(i)?.let { read(it, left - 1, out, seen) }
    }

    private fun show(pkg: String, hit: Hit) {
        val now = SystemClock.elapsedRealtime()
        // 구글플레이 결제창이면 그 창을 연 게임이나 웹툰 앱의 결제로 본다.
        val owner = if (pkg == Detector.PLAY) opener(now) else pkg
        if (Store.current != null || now - launchedAt < 1500 || Store.passed(owner) || Store.passed(pkg)) return
        launchedAt = now
        Store.current = Store.Detected(owner, targets[owner] ?: owner, hit.amount)
        startActivity(Intent(this, PauseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    private fun opener(now: Long): String =
        windows.firstNotNullOfOrNull { w -> w.root?.packageName?.toString()?.takeIf { it in targets && it != Detector.PLAY } }
            ?: lastApp.takeIf { it in targets && now - lastAppAt < 5 * 60_000 }
            ?: Detector.PLAY
}
