package com.jamkkanman.app

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject

private const val HOST = "appassets.androidplatform.net"

/** 앱에 넣어 둔 웹앱을 보여 주는 화면. */
abstract class WebActivity : ComponentActivity() {
    protected lateinit var web: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var exportText = ""

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        fileCallback?.onReceiveValue(uri?.let { arrayOf(it) } ?: emptyArray())
        fileCallback = null
    }
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(exportText.toByteArray()) } }.isSuccess
            Toast.makeText(this, if (ok) "내보냈어요." else "내보내지 못했어요.", Toast.LENGTH_SHORT).show()
        }
        exportText = ""
    }

    abstract fun onBack()

    protected fun background(color: Int) = findViewById<FrameLayout>(android.R.id.content).setBackgroundColor(color)

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        web = WebView(this)
        web.setBackgroundColor(0)
        setContentView(web)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = onBack()
        })

        val loader = WebViewAssetLoader.Builder().setDomain(HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, r: WebResourceRequest) = loader.shouldInterceptRequest(r.url)
            // 환불 페이지 같은 바깥 주소는 브라우저로 연다.
            override fun shouldOverrideUrlLoading(view: WebView, r: WebResourceRequest): Boolean {
                if (r.url.host == HOST) return false
                if (r.url.scheme == "https") runCatching { startActivity(Intent(Intent.ACTION_VIEW, r.url)) }
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(v: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(emptyArray())
                fileCallback = cb
                openFile.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                return true
            }
        }
        web.addJavascriptInterface(Bridge(), "Native")
        web.loadUrl("https://$HOST/assets/web/index.html")
    }

    override fun onResume() { super.onResume(); web.onResume() }
    override fun onPause() { web.onPause(); super.onPause() }
    override fun onDestroy() { web.destroy(); super.onDestroy() }

    /** app.js의 `native`. 앱에 넣어 둔 화면만 열리므로 바깥 웹페이지는 부를 수 없다. */
    @Suppress("unused")
    inner class Bridge {
        private val c get() = this@WebActivity

        @JavascriptInterface fun setOff(json: String) = Store.prefs(c).edit().putString(Store.OFF, json).apply()
        @JavascriptInterface fun pending(): String = Store.json(if (c is PauseActivity) Store.current else null)
        @JavascriptInterface fun quit() = runOnUiThread { (c as? PauseActivity)?.leave() }
        @JavascriptInterface fun pass() = runOnUiThread { (c as? PauseActivity)?.pass() }
        @JavascriptInterface fun openAccessibility() = runOnUiThread { 
            // 설정 목록에서 이 앱의 줄을 눈에 띄게 한다. 지원하지 않는 폰에서는 그냥 목록만 열린다.
            val key = ComponentName(c, PayWatchService::class.java).flattenToString()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", key)
                .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) }))
        }
        /** 상태 표시줄 뒤를 화면과 같은 색(#rrggbb)으로 칠한다. */
        @JavascriptInterface fun tint(hex: String) = runOnUiThread {
            val color = runCatching { Color.parseColor(hex) }.getOrNull() ?: return@runOnUiThread
            background(color)
            WindowCompat.getInsetsController(window, web).run {
                isAppearanceLightStatusBars = ColorUtils.calculateLuminance(color) > .4
                isAppearanceLightNavigationBars = isAppearanceLightStatusBars
            }
        }
        @JavascriptInterface fun haptic(kind: String) = runOnUiThread {
            val good = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
            web.performHapticFeedback(if (kind == "good") good else HapticFeedbackConstants.KEYBOARD_TAP)
        }
        @JavascriptInterface fun diagOn() = Store.diagOn(c)
        @JavascriptInterface fun diagLog() = Store.diagLog(c)
        @JavascriptInterface fun setDiag(on: Boolean) = Store.setDiag(c, on)
        @JavascriptInterface fun exportFile(name: String, text: String) = runOnUiThread { exportText = text; saveFile.launch(name) }

        @JavascriptInterface fun serviceEnabled(): Boolean {
            val me = ComponentName(c, PayWatchService::class.java)
            return Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
                .split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        @JavascriptInterface fun installedApps(): String {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = packageManager.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
                .filter { it.first != packageName }.distinctBy { it.first }.sortedBy { it.second }
            return JSONArray(apps.map { JSONObject().put("pkg", it.first).put("name", it.second) }).toString()
        }
    }
}

class MainActivity : WebActivity() {
    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(state)
        paint()
    }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); enableEdgeToEdge(); paint() }

    // style.css의 --bg와 같은 색.
    private fun paint() {
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        background(if (dark) 0xFF14171C.toInt() else 0xFFF3F5F8.toInt())
    }

    override fun onBack() { if (web.canGoBack()) web.goBack() else finish() }
}

/** 결제 화면 위에 뜨는 팝업. */
class PauseActivity : WebActivity() {
    private var mine: Store.Detected? = null

    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        super.onCreate(state)
        background(getColor(R.color.amber))
        mine = Store.current
        if (mine == null) finish()
    }

    /** 결제 화면으로 돌아가지 않고 홈으로 나간다. */
    fun leave() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    fun pass() { mine?.let { Store.pass(it.pkg) }; finish() }

    override fun onBack() = leave()

    // 다른 화면으로 나가면 닫는다. 결제 화면으로 돌아오면 다시 뜬다.
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }
    override fun onDestroy() { if (Store.current === mine) Store.current = null; super.onDestroy() }
}
