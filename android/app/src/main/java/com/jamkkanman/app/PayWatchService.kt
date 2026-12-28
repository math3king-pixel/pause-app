package com.jamkkanman.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** 모든 앱에서(사용자가 끈 앱은 빼고) 결제 화면을 알아채고 [PauseActivity]를 띄운다. */
class PayWatchService : AccessibilityService() {
    private val scope = MainScope()
    private val handler = Handler(Looper.getMainLooper())
    private var off = emptySet<String>()
    private var home = ""
    private val launchable = HashMap<String, Boolean>()
    private var launchedAt = 0L
    private var lastApp = ""
    private var lastAppAt = 0L
    private var scanQueued = false
    private var backUntil = 0L
    private var backed = false
    private val stepBack = object : Runnable {
        override fun run() {
            scanScreen()
            // 끝날 때도 한 번 더 본다. 아직 결제 화면이면 팝업이 다시 뜬다.
            if (SystemClock.elapsedRealtime() < backUntil) handler.postDelayed(this, 200) else handler.postDelayed(scan, 100)
        }
    }
    private val scan = Runnable { scanQueued = false; scanScreen() }

    override fun onServiceConnected() {
        running = this
        scope.launch { Repo.get(this@PayWatchService).apps.collect { list -> off = list.filter { !it.guard }.mapNotNullTo(HashSet()) { it.pkg } } }
        home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName.orEmpty()
    }

    override fun onDestroy() {
        scope.cancel()
        running = null
        handler.removeCallbacks(scan)
        handler.removeCallbacks(stepBack)
        super.onDestroy()
    }

    override fun onInterrupt() {}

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
        val hit = Detector.screen(pkg, items) ?: return
        if (SystemClock.elapsedRealtime() >= backUntil) return show(pkg, hit)
        if (!backed) { backed = true; performGlobalAction(GLOBAL_ACTION_BACK) }
    }

    /** [near]: 누를 수 있는 부모까지 남은 단계. 버튼 안의 글자도 버튼으로 본다. */
    private fun read(n: AccessibilityNodeInfo, near: Int, out: MutableList<Item>, seen: IntArray) {
        if (seen[0]++ > 2000 || !n.isVisibleToUser) return
        val left = if (n.isClickable || n.className?.endsWith("Button") == true) 3 else near
        val text = n.text?.toString()?.ifBlank { null } ?: n.contentDescription?.toString()
        if (!text.isNullOrBlank() && !n.isEditable && !n.isPassword) out += Item(text.trim(), left > 0)
        for (i in 0 until n.childCount) n.getChild(i)?.let { read(it, left - 1, out, seen) }
    }

    /** 그만둔 뒤, 결제 화면이 남아 있으면 뒤로 가기를 한 번 눌러 그 앞 화면으로 돌려보낸다. */
    fun leavePayment() {
        backed = false
        backUntil = SystemClock.elapsedRealtime() + 2500
        handler.removeCallbacks(stepBack)
        handler.postDelayed(stepBack, 200)
    }

    private fun show(pkg: String, hit: Hit) {
        val now = SystemClock.elapsedRealtime()
        if (now < backUntil) return
        // 구글플레이 결제창이면 그 창을 연 게임이나 웹툰 앱의 결제로 본다.
        val owner = if (pkg == Detector.PLAY) opener(now) else pkg
        if (Store.current != null || now - launchedAt < 1500 || Store.passed(owner) || Store.passed(pkg) || owner in off) return
        launchedAt = now
        Store.current = describe(owner, hit.amount)
        startActivity(Intent(this, PauseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    companion object {
        /** 켜져 있는 서비스. 권한이 꺼져 있으면 null. */
        var running: PayWatchService? = null
            private set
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
