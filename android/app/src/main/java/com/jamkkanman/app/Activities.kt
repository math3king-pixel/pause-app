package com.jamkkanman.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** 접근성 권한. */
object Guard {
    private fun me(c: Context) = ComponentName(c, PayWatchService::class.java)

    fun on(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').any { ComponentName.unflattenFromString(it) == me(c) }

    /** 설정 목록에서 이 앱의 줄을 눈에 띄게 한다. 지원하지 않는 폰에서는 그냥 목록만 열린다. */
    fun settings(c: Context): Intent {
        val key = me(c).flattenToString()
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
    }
}

/** 화면이 닫혀도 저장은 끝까지 한다. 한 번에 하나만 해서 두 번 눌러도 기록이 겹치지 않는다. */
private object Saver {
    private val scope = MainScope()
    private var busy = false
    fun run(c: Context, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { work() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                android.util.Log.e("Jamkkanman", "save failed", e)
                Toast.makeText(c.applicationContext, "저장하지 못했어요. 다시 눌러 주세요.", Toast.LENGTH_SHORT).show()
            } finally { busy = false }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(state)
        setContent { AppTheme { App() } }
    }

    @Composable
    private fun App() {
        val repo = remember { Repo.get(this) }
        val state by repo.state.collectAsStateWithLifecycle(null)
        var screen by remember { mutableStateOf<Screen?>(null) }
        var guardOn by remember { mutableStateOf(Guard.on(this)) }
        var incoming by remember { mutableStateOf<Backup?>(null) }
        LifecycleResumeEffect(Unit) { guardOn = Guard.on(this@MainActivity); onPauseOrDispose {} }

        LaunchedEffect(Unit) {
            repo.firstRun(withContext(Dispatchers.IO) { launchable(this@MainActivity).map { it.first }.toSet() })
            // 처음 켰으면 허가 화면부터 보여 준다.
            val welcomed = "welcomed" in repo.state.first().meta
            if (!welcomed) repo.putMeta(mapOf("welcomed" to 1))
            screen = if (!welcomed && !guardOn) Screen.Guard else Screen.Home
        }

        val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) Saver.run(this) {
                val s = repo.state.first()
                val text = Backup(s.apps, s.payments, s.pauses, s.baseline, s.startedAt).text()
                withContext(Dispatchers.IO) { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
                toast("내보냈어요.")
            }
        }
        val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) lifecycleScope.launch {
                incoming = withContext(Dispatchers.IO) { runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()?.let(Backup::parse) }
                if (incoming == null) toast("이 앱에서 내보낸 파일이 아니에요. 바뀐 것은 없어요.")
            }
        }
        val act = remember {
            Actions(
                go = { screen = it },
                save = { then, message, work -> Saver.run(this) { repo.work(); if (then != null) screen = then; if (message != null) toast(message) } },
                want = { app, amount -> Saver.run(this) { screen = Screen.Popup(repo.ask(app, amount)) } },
                export = { saveFile.launch("잠깐만-기록-${LocalDate.now()}.json") },
                import = { openFile.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
                open = { runCatching { startActivity(it) }.onFailure { toast("열 수 있는 앱이 없어요.") } },
            )
        }

        BackHandler(screen != null && screen != Screen.Home) {
            screen = when (screen) { is Screen.EditPayment -> Screen.Records; is Screen.EditApp -> Screen.Settings; else -> Screen.Home }
        }
        incoming?.let { b ->
            AlertDialog({ incoming = null }, { TextButton({ incoming = null; act.save(Screen.Home, "불러왔어요.") { merge(b) } }) { Text("불러오기", color = ui.ink) } },
                dismissButton = { TextButton({ incoming = null }) { Text("취소", color = ui.ink) } }, text = { Text("결제 ${b.payments.size}건을 불러올까요? 지금 기록에 합쳐요.") })
        }

        val tabs = screen == Screen.Home || screen == Screen.Records || screen == Screen.Settings || screen is Screen.WeekOf
        val full = screen is Screen.Popup || screen is Screen.Saved
        val bg = ui.bg
        SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = full || bg.luminance() > .4f
                isAppearanceLightNavigationBars = isAppearanceLightStatusBars
            }
        }
        Box(Modifier.fillMaxSize().background(bg)) {
            val s = state ?: return@Box
            val now = screen ?: return@Box
            val safe = WindowInsets.safeDrawing.asPaddingValues()
            val pad = PaddingValues(top = safe.calculateTopPadding(), bottom = safe.calculateBottomPadding() + if (tabs) 72.dp else 0.dp)
            key(now) {
                when (now) {
                    Screen.Home -> HomeScreen(s, guardOn, pad, act)
                    Screen.Records -> RecordsScreen(s, pad, act)
                    is Screen.WeekOf -> WeekScreen(s, now.offset, pad, act)
                    Screen.Settings -> SettingsScreen(s, guardOn, pad, act)
                    Screen.Guard -> GuardScreen(guardOn, pad, act)
                    Screen.Want -> WantScreen(s, pad, act)
                    is Screen.Popup -> PauseScreen(s, now.ask, true,
                        onQuit = { Saver.run(this@MainActivity) { repo.quit(now.ask); screen = Screen.Saved(now.ask.amount) } },
                        onBuy = { Saver.run(this@MainActivity) { screen = Screen.After(repo.buy(now.ask)) } })
                    is Screen.Saved -> SavedScreen(s, now.amount) { screen = Screen.Home }
                    is Screen.After -> AfterScreen(s, now.id, pad, act)
                    is Screen.EditPayment -> EditPaymentScreen(s, now.id, pad, act)
                    is Screen.EditApp -> EditAppScreen(s, now.id, pad, act)
                }
            }
            if (tabs) TabBar(now, Modifier.align(Alignment.BottomCenter)) { screen = it }
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}

@Composable
private fun TabBar(now: Screen, modifier: Modifier, go: (Screen) -> Unit) {
    val tick = rememberTick()
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp, 26.dp)).background(ui.card).navigationBarsPadding().height(70.dp).padding(horizontal = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
        listOf(Triple("홈", Icons.home, Screen.Home), Triple("기록", Icons.records, Screen.Records), Triple("주간", Icons.week, Screen.WeekOf()), Triple("설정", Icons.settings, Screen.Settings)).forEach { (label, icon, to) ->
            val on = now == to || (now is Screen.WeekOf && to is Screen.WeekOf)
            val p by animateFloatAsState(if (on) 1f else 0f, spring(.5f, 500f), label = "tab")
            Column(Modifier.weight(1f).selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { tick(); go(to) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(50.dp, 30.dp), Alignment.Center) {
                    Box(Modifier.fillMaxSize().graphicsLayer { scaleX = p; scaleY = p; alpha = p.coerceIn(0f, 1f) }.background(Amber, RoundedCornerShape(15.dp)))
                    Icon(icon, null, Modifier.size(24.dp), tint = if (on) AmberInk else ui.sub)
                }
                Text(label, fontSize = 13.sp, lineHeight = 18.sp, color = if (on) ui.ink else ui.sub, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Bold)
            }
        }
    }
}

/** 결제 화면 위에 뜨는 팝업. */
class PauseActivity : ComponentActivity() {
    private var mine: Store.Detected? = null

    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        super.onCreate(state)
        val hit = Store.current ?: return finish()
        mine = hit
        val repo = Repo.get(this)
        setContent {
            AppTheme {
                val s by repo.state.collectAsStateWithLifecycle(null)
                var ask by remember { mutableStateOf<Ask?>(null) }
                var saved by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { ask = repo.ask(repo.find(hit), hit.amount) }
                BackHandler { leave() }
                val a = ask; val now = s
                Box(Modifier.fillMaxSize().background(Amber)) {
                    if (a == null || now == null) return@Box
                    if (saved) SavedScreen(now, a.amount, ::leave)
                    else PauseScreen(now, a, false,
                        onQuit = { Saver.run(this@PauseActivity) { repo.quit(a); saved = true } },
                        onBuy = { Saver.run(this@PauseActivity) { repo.buy(a); Store.pass(hit.pkg); finish() } })
                }
            }
        }
    }

    /** 쓰던 앱으로 돌아가되, 결제 화면은 닫고 그 앞 화면을 보여 준다. */
    private fun leave() {
        if (isFinishing) return
        val service = PayWatchService.running
        if (service == null) startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
        if (Store.current === mine) Store.current = null
        service?.leavePayment()
    }

    // 다른 화면으로 나가면 닫는다. 결제 화면으로 돌아오면 다시 뜬다.
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }
    override fun onDestroy() { if (Store.current === mine) Store.current = null; super.onDestroy() }
}
