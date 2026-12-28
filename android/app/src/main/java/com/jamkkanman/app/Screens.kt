package com.jamkkanman.app

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface Screen {
    data object Home : Screen
    data object Records : Screen
    data class WeekOf(val offset: Int = 0) : Screen
    data object Settings : Screen
    data object Guard : Screen
    data object Want : Screen
    data class Popup(val ask: Ask) : Screen
    data class Saved(val amount: Long?) : Screen
    data class After(val id: String) : Screen
    data class EditPayment(val id: String?) : Screen
    data class EditApp(val id: String?) : Screen
}

/** 화면이 시키는 일. 실제로 하는 곳은 [MainActivity]. */
class Actions(
    val go: (Screen) -> Unit,
    /** 저장하고, 끝나면 [then] 화면으로 간다. */
    val save: (then: Screen?, toast: String?, work: suspend Repo.() -> Unit) -> Unit,
    val want: (PayApp, Long) -> Unit,
    val export: () -> Unit,
    val import: () -> Unit,
    val open: (Intent) -> Unit,
)

private val dayTime = DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN)
private val monthDay = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN)
private fun time(at: Long): LocalDateTime = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime()
private fun percent(r: Float?) = if (r == null) "-" else "${Math.round(r * 100)}%"

@Composable
private fun Page(pad: PaddingValues, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().imePadding(), Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 480.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(pad).padding(18.dp, 20.dp), Arrangement.spacedBy(14.dp), content = content)
}

@Composable
fun HomeScreen(s: AppState, guardOn: Boolean, pad: PaddingValues, act: Actions) = Page(pad) {
    val now = System.currentTimeMillis()
    val month = Logic.month(s.payments, now)
    val last = Logic.last(s.payments, now)
    val gap = last?.let { Logic.daysBetween(it.at, now) }
    val pending = s.payments.filter { it.status == Status.PENDING }.sortedBy { it.at }

    if (!guardOn) Banner("자동 팝업이 꺼져 있어요", null, "켜는 방법 보기", Modifier.enter()) { act.go(Screen.Guard) }
    pending.firstOrNull()?.let { p ->
        Banner(p.appName + (if (p.amount > 0) " " + won(p.amount) else "") + ", 샀나요?", if (pending.size > 1) "확인할 결제가 ${pending.size}건 있어요." else null, "확인하기", Modifier.enter()) { act.go(Screen.After(p.id)) }
    }
    Row(Modifier.fillMaxWidth().enter(1), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f).padding(bottom = 10.dp)) {
            Sub("이번 달 쓴 돈")
            val total = month.sumOf { it.amount }
            CountWon(total, if (total >= 1_000_000) 31.sp else 40.sp)
            Text(when (gap) { null -> "아직 결제 기록이 없어요"; 0 -> "오늘 결제했어요"; else -> "${gap}일째 안 샀어요" })
        }
        Mascot(if ((gap ?: 0) >= 3) Mood.HAPPY else Mood.CALM, 124.dp, lively = false)
    }
    Chunky("사고 싶다", Modifier.fillMaxWidth().enter(2), Look.MAIN, 74.dp, 22.sp) { act.go(Screen.Want) }
    Calendar(Logic.monthDays(s.payments, now, s.startedAt), Logic.day(now), Modifier.enter(3))
    val limits = s.active.filter { it.monthLimit > 0 }
    if (limits.isNotEmpty()) Card(Modifier.enter(4)) {
        Head("월 한도")
        limits.forEach { a ->
            val used = month.filter { it.appId == a.id }.sumOf { it.amount }
            val left = a.monthLimit - used
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(a.name, Modifier.weight(1f))
                Text(if (left < 0) won(-left) + " 넘음" else won(left) + " 남음", color = if (left < 0) ui.bad else ui.ink, fontWeight = FontWeight.ExtraBold)
            }
            Bar(used.toFloat() / a.monthLimit, if (left < 0) Coral else Amber, 14.dp)
        }
    }
    if (s.baseline.isEmpty()) Card(Modifier.enter(5)) {
        Head("먼저 할 일")
        Text("지난 3개월 동안 쓴 횟수와 금액을 적어 두면, 줄었는지 비교할 수 있어요.")
        Chunky("기준값 적기") { act.go(Screen.Settings) }
    }
}

@Composable
private fun Calendar(days: List<DayState>, today: LocalDate, modifier: Modifier) = Card(modifier) {
    Head("이번 달 안 산 날 ${days.count { it == DayState.FREE }}일")
    val blanks = today.withDayOfMonth(1).dayOfWeek.value - 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(6.dp)) { "월화수목금토일".forEach { Box(Modifier.weight(1f), Alignment.Center) { Sub(it.toString()) } } }
        (List(blanks) { null } + days.indices.toList()).chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (n in 0..6) {
                    val i = week.getOrNull(n)
                    Box(Modifier.weight(1f).aspectRatio(1f), Alignment.Center) { if (i != null) Day(i, days[i], i + 1 == today.dayOfMonth) }
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(12.dp).background(Amber, CircleShape)); Sub("안 산 날"); Spacer(Modifier.width(6.dp))
        Box(Modifier.size(12.dp).border(2.5.dp, Coral, CircleShape)); Sub("산 날")
    }
}

@Composable
private fun Day(i: Int, state: DayState, today: Boolean) {
    val mark = when (state) {
        DayState.FREE -> Modifier.background(Amber, CircleShape)
        DayState.BOUGHT -> Modifier.border(2.5.dp, Coral, CircleShape)
        else -> Modifier
    }
    val ring = if (today) Modifier.border(2.5.dp, ui.ink, CircleShape).padding(4.dp) else Modifier
    Box(Modifier.fillMaxSize().pop(150 + i * 12).then(ring).then(mark).clearAndSetSemantics { contentDescription = "${i + 1}일 ${state.label}" }, Alignment.Center) {
        Text("${i + 1}", fontSize = 14.sp, color = when (state) { DayState.FREE -> AmberInk; DayState.BOUGHT -> ui.ink; else -> ui.sub })
    }
}

@Composable
fun WantScreen(s: AppState, pad: PaddingValues, act: Actions) = Page(pad) {
    if (s.active.isEmpty()) {
        Column(Modifier.fillMaxWidth().enter(), horizontalAlignment = Alignment.CenterHorizontally) { Mascot(Mood.CALM, 150.dp); Title("등록된 앱이 없어요") }
        Chunky("앱 추가하기", Modifier.fillMaxWidth().enter(1), Look.MAIN, 56.dp) { act.go(Screen.EditApp(null)) }
        return@Page
    }
    var app by remember { mutableStateOf(s.active.first()) }
    var amount by remember { mutableStateOf(app.price.takeIf { it > 0 }?.toString().orEmpty()) }
    Title("무엇을 사려고 해요?", Modifier.enter(0, true))
    Column(Modifier.enter(1, true)) {
        Chips(s.active, app, { it.name }, { Icon(Icons.of(it.kind), null, Modifier.size(22.dp), tint = if (it == app) AmberInk else ui.ink) }) { app = it; amount = it.price.takeIf { p -> p > 0 }?.toString().orEmpty() }
    }
    Field("금액(원)", amount, Modifier.enter(2, true), big = true) { amount = it }
    val n = amount.toLongOrNull() ?: 0
    Chunky("다음", Modifier.fillMaxWidth().enter(3, true), Look.MAIN, 58.dp, 18.sp, n > 0) { act.want(app, n) }
    Chunky("돌아가기", Modifier.fillMaxWidth().enter(4, true)) { act.go(Screen.Home) }
}

@Composable
fun AfterScreen(s: AppState, id: String, pad: PaddingValues, act: Actions) = Page(pad) {
    val p = s.payments.firstOrNull { it.id == id } ?: return@Page
    val regret = p.feeling == Feeling.REGRET
    Box(Modifier.fillMaxWidth().enter(), Alignment.Center) { Mascot(if (regret) Mood.SAD else Mood.CALM, 150.dp) }
    Sub("${p.appName} ${p.kind.item}, ${time(p.at).format(dayTime)}", Modifier.enter(1, true))
    if (p.status == Status.PENDING) {
        Title((if (p.amount > 0) won(p.amount) + ", " else "") + "실제로 샀나요?", Modifier.enter(1, true))
        Text("앱에서 결제를 마친 뒤에 눌러 주세요. 나중에 홈에서 답해도 돼요.", Modifier.enter(2, true))
        if (p.amount > 0) Chunky("샀어요", Modifier.fillMaxWidth().enter(3, true), Look.MAIN, 58.dp, 18.sp) { act.save(null, null) { put(p.copy(status = Status.NORMAL)) } }
        else Chunky("샀어요, 금액 적기", Modifier.fillMaxWidth().enter(3, true), Look.MAIN, 58.dp, 18.sp) { act.go(Screen.EditPayment(id)) }
        Row(Modifier.enter(4, true), Arrangement.spacedBy(10.dp)) {
            if (p.amount > 0) Chunky("금액이 달라요", Modifier.weight(1f)) { act.go(Screen.EditPayment(id)) }
            Chunky("안 샀어요", Modifier.weight(1f)) { act.save(Screen.Saved(p.amount), null) { notBought(p) } }
        }
        Chunky("나중에 답하기", Modifier.fillMaxWidth().enter(5, true)) { act.go(Screen.Home) }
        return@Page
    }
    Title("사고 나니 어때요?")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Chunky("잘 샀어요", Modifier.weight(1f), height = 58.dp) { act.save(Screen.Home, "기록했어요.") { put(p.copy(feeling = Feeling.GOOD)) } }
        Chunky("후회돼요", Modifier.weight(1f), if (regret) Look.MAIN else Look.PLAIN, 58.dp) { act.save(null, null) { put(p.copy(feeling = Feeling.REGRET)) } }
    }
    if (regret) Card(Modifier.enter()) {
        Head("환불 요청하기")
        Text("구글플레이는 산 뒤 48시간 안에 요청해야 승인되기 쉬워요. 다른 앱은 그 앱의 주문 내역에서 취소할 수 있어요.")
        Chunky("구글플레이 환불 페이지 열기", Modifier.fillMaxWidth()) { act.open(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://support.google.com/googleplay/workflow/9813244"))) }
        Sub("환불받았다면 눌러 주세요. 이번 달 금액에서 빠져요.")
        Chunky("환불받았어요", Modifier.fillMaxWidth()) { act.save(Screen.Home, "이번 달 금액에서 뺐어요.") { put(p.copy(status = Status.REFUNDED)) } }
    }
    Chunky("홈으로", Modifier.fillMaxWidth()) { act.go(Screen.Home) }
}

/** 목록 한 줄. */
@Composable
private fun Line(pkg: String?, kind: Kind, title: String, sub: String, end: String, off: Boolean = false, onClick: () -> Unit) {
    val tick = rememberTick()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ui.card).clickable { tick(); onClick() }.padding(14.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        AppIcon(pkg, kind)
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Sub(sub) }
        Text(end, fontWeight = FontWeight.ExtraBold, color = if (off) ui.sub else ui.ink, textDecoration = if (off) TextDecoration.LineThrough else null)
    }
}

@Composable
fun RecordsScreen(s: AppState, pad: PaddingValues, act: Actions) = Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
    val pkgs = remember(s.apps) { s.apps.associate { it.id to it.pkg } }
    LazyColumn(Modifier.widthIn(max = 480.dp).fillMaxSize(), contentPadding = PaddingValues(18.dp, pad.calculateTopPadding() + 20.dp, 18.dp, pad.calculateBottomPadding() + 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Title("결제 기록", Modifier.enter()) }
        item { Chunky("결제 직접 적기", Modifier.fillMaxWidth().padding(vertical = 6.dp).enter(1), Look.MAIN, 56.dp, 18.sp, s.active.isNotEmpty()) { act.go(Screen.EditPayment(null)) } }
        item { Head("모두 ${s.payments.size}건", Modifier.padding(top = 8.dp).enter(2)) }
        if (s.payments.isEmpty()) item {
            Card(Modifier.enter(3)) { Box(Modifier.fillMaxWidth(), Alignment.Center) { Mascot(Mood.CALM, 140.dp) }; Text("결제하면 여기에 쌓여요. 이미 산 것은 직접 적을 수 있어요.") }
        }
        items(s.payments, { it.id }) { p ->
            val note = (if (p.status == Status.NORMAL) "" else " · " + p.status.label) + (if (p.feeling == Feeling.REGRET) " · 후회" else "")
            Box(Modifier.animateItem().enter(3)) {
                Line(pkgs[p.appId], p.kind, p.appName, time(p.at).format(dayTime) + note, if (p.amount > 0) won(p.amount) else "금액 모름", p.status == Status.CANCELED || p.status == Status.REFUNDED) { act.go(Screen.EditPayment(p.id)) }
            }
        }
    }
}

@Composable
fun EditPaymentScreen(s: AppState, id: String?, pad: PaddingValues, act: Actions) = Page(pad) {
    val old = remember { s.payments.firstOrNull { it.id == id } }
    val apps = remember { s.apps.filter { !it.archived || it.id == old?.appId } }
    var app by remember { mutableStateOf(if (old == null) apps.firstOrNull() else apps.firstOrNull { it.id == old.appId }) }
    var amount by remember { mutableStateOf(old?.amount?.takeIf { it > 0 }?.toString().orEmpty()) }
    var at by remember { mutableLongStateOf(old?.at ?: System.currentTimeMillis()) }
    var status by remember { mutableStateOf(old?.status?.takeIf { it != Status.PENDING } ?: Status.NORMAL) }
    var asking by remember { mutableStateOf(false) }
    val c = LocalContext.current

    Title(if (old == null) "결제 적기" else "결제 고치기", Modifier.enter(0, true))
    Column(Modifier.enter(1, true), Arrangement.spacedBy(6.dp)) { Sub("앱"); Chips(apps, app, { it.name }) { app = it } }
    Field("금액(원)", amount, Modifier.enter(2, true), big = true) { amount = it }
    Column(Modifier.enter(3, true), Arrangement.spacedBy(6.dp)) {
        Sub("산 때")
        Chunky(time(at).format(dayTime), Modifier.fillMaxWidth()) { pickTime(c, at) { at = minOf(it, System.currentTimeMillis()) } }
    }
    Column(Modifier.enter(4, true), Arrangement.spacedBy(6.dp)) { Sub("상태"); Chips(listOf(Status.NORMAL, Status.CANCELED, Status.REFUNDED), status, { it.label }) { status = it } }
    val n = amount.toLongOrNull() ?: 0
    Chunky("저장", Modifier.fillMaxWidth().enter(5, true), Look.MAIN, 58.dp, 18.sp, n > 0 && (app != null || old != null)) {
        val base = old ?: Payment(newId(), at, n, "", "", Kind.SHOPPING)
        val row = base.copy(amount = n, at = at, status = status, appId = app?.id ?: base.appId, appName = app?.name ?: base.appName, kind = app?.kind ?: base.kind)
        val askFeeling = old?.status == Status.PENDING && status == Status.NORMAL
        act.save(if (askFeeling) Screen.After(row.id) else Screen.Records, if (askFeeling) null else "저장했어요.") { put(row) }
    }
    Row(Modifier.enter(6, true), Arrangement.spacedBy(10.dp)) {
        Chunky("취소", Modifier.weight(1f)) { act.go(Screen.Records) }
        if (old != null) Chunky("삭제", Modifier.weight(1f)) { asking = true }
    }
    if (asking && old != null) Confirm("이 결제 기록을 지울까요?", "지우기", { asking = false }) { act.save(Screen.Records, "지웠어요.") { deletePayment(old.id) } }
}

private fun pickTime(c: Context, at: Long, done: (Long) -> Unit) {
    val t = time(at)
    DatePickerDialog(c, { _, y, m, d ->
        TimePickerDialog(c, { _, h, min -> done(LocalDateTime.of(y, m + 1, d, h, min).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }, t.hour, t.minute, false).show()
    }, t.year, t.monthValue - 1, t.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
}

@Composable
private fun Confirm(text: String, yes: String, close: () -> Unit, onYes: () -> Unit) = AlertDialog(
    close, { TextButton({ close(); onYes() }) { Text(yes, color = ui.bad) } },
    dismissButton = { TextButton(close) { Text("취소", color = ui.ink) } }, text = { Text(text) },
)

@Composable
fun WeekScreen(s: AppState, offset: Int, pad: PaddingValues, act: Actions) = Page(pad) {
    val now = System.currentTimeMillis()
    val a = Logic.week(s.payments, s.pauses, now, offset)
    val b = Logic.week(s.payments, s.pauses, now, offset - 1)
    val base = Logic.rates(s.baseline)
    Column(Modifier.enter()) {
        Title(if (offset == 0) "이번 주 요약" else "주간 요약")
        Sub("${a.from.format(monthDay)} ~ ${a.to.format(monthDay)}" + if (offset == 0) " · 아직 진행 중이에요" else "")
    }
    Card(Modifier.enter(1)) {
        val diff = b.amount - a.amount
        Head(when {
            a.amount == 0L && b.amount == 0L -> "아직 쓴 돈이 없어요"
            diff > 0 -> "그 전 주보다 ${won(diff)} 덜 썼어요"
            diff < 0 -> "그 전 주보다 ${won(-diff)} 더 썼어요"
            else -> "그 전 주와 똑같이 썼어요"
        })
        val max = maxOf(a.amount, b.amount, 1).toFloat()
        Versus(if (offset == 0) "이번 주" else "이 주", a.amount, a.amount / max, Amber)
        Versus("그 전 주", b.amount, b.amount / max, ui.sub.copy(alpha = .45f))
    }
    Row(Modifier.enter(2), Arrangement.spacedBy(12.dp)) { Tile("산 횟수", "${a.count}번", "${b.count}번"); Tile("그만둔 횟수", "${a.stopped}번", "${b.stopped}번") }
    Row(Modifier.enter(3), Arrangement.spacedBy(12.dp)) { Tile("그만둔 비율", percent(a.stopRate), percent(b.stopRate)); Tile("후회한 비율", percent(a.regretRate), percent(b.regretRate)) }
    Row(Modifier.enter(4), Arrangement.spacedBy(10.dp)) {
        Chunky("이전 주", Modifier.weight(1f)) { act.go(Screen.WeekOf(offset - 1)) }
        Chunky("다음 주", Modifier.weight(1f), enabled = offset < 0) { act.go(Screen.WeekOf(offset + 1)) }
    }
    Card(Modifier.enter(5)) {
        Head("앱을 쓰기 전과 비교")
        Text(if (base == null) "설정에서 지난 3개월 기준값을 적으면 여기에 나와요." else String.format(Locale.US, "지난 3개월에는 한 주에 평균 %.1f번, %s을 썼어요.", base.weekCount, won(base.weekAmount)))
    }
}

@Composable
private fun Versus(label: String, amount: Long, part: Float, color: Color) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Sub(label); Text(won(amount), fontWeight = FontWeight.ExtraBold) }
    Bar(part, color, 20.dp)
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tile(label: String, now: String, before: String) =
    Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(ui.card).padding(16.dp)) {
        Sub(label); Text(now, fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold); Sub("그 전 주 $before")
    }

@Composable
fun SettingsScreen(s: AppState, guardOn: Boolean, pad: PaddingValues, act: Actions) = Page(pad) {
    Title("설정", Modifier.enter())
    Card(Modifier.enter(1)) {
        Head("자동 팝업")
        Text(if (guardOn) "켜져 있어요. 어떤 앱이든 결제하려고 하면 떠요." else "꺼져 있어요.")
        Chunky(if (guardOn) "자동 팝업 관리" else "자동 팝업 켜기", Modifier.fillMaxWidth(), if (guardOn) Look.PLAIN else Look.MAIN) { act.go(Screen.Guard) }
    }
    Column(Modifier.enter(2), Arrangement.spacedBy(8.dp)) {
        Head("앱과 월 한도", Modifier.padding(top = 8.dp))
        Sub("등록하지 않은 앱에서도 떠요. 월 한도를 정하거나 팝업을 끄고 싶은 앱만 고치면 돼요.")
        s.active.forEach { a -> Line(a.pkg, a.kind, a.name, a.kind.label + if (a.guard) "" else " · 자동 팝업 끔", if (a.monthLimit > 0) "월 " + won(a.monthLimit) else "한도 없음") { act.go(Screen.EditApp(a.id)) } }
        Chunky("앱 추가", Modifier.fillMaxWidth()) { act.go(Screen.EditApp(null)) }
    }
    Column(Modifier.enter(3), Arrangement.spacedBy(10.dp)) {
        Head("지난 3개월 기준값", Modifier.padding(top = 8.dp))
        Sub("각 앱의 주문·구매 내역을 보고 적어 주세요. 안 쓴 것은 비워 둬도 돼요.")
        val values = remember { mutableStateMapOf<String, String>().apply { s.baseline.forEach { (k, v) -> put(k, v.toString()) } } }
        Kind.entries.forEach { k ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Count" to "횟수", "Amount" to "금액(원)").forEach { (key, label) -> Field("${k.label} $label", values[k.key + key].orEmpty(), Modifier.weight(1f)) { values[k.key + key] = it } }
            }
        }
        Chunky("기준값 저장", Modifier.fillMaxWidth(), Look.MAIN, 56.dp) {
            val m = Kind.entries.flatMap { listOf(it.key + "Count", it.key + "Amount") }.associateWith { values[it]?.toLongOrNull() ?: 0 }
            act.save(null, "한 달 평균 ${won(Logic.rates(m)?.monthAmount ?: 0.0)}이에요.") { putMeta(m) }
        }
    }
    Card(Modifier.enter(4)) {
        Head("기록 옮기기")
        Sub("기록은 이 폰에만 있어요. 앱을 지우면 함께 사라지니 가끔 파일로 내보내 두세요.")
        Chunky("파일로 내보내기", Modifier.fillMaxWidth(), onClick = act.export)
        Chunky("파일 불러오기", Modifier.fillMaxWidth(), onClick = act.import)
    }
}

private class PhoneApp(val pkg: String, val name: String)

fun launchable(c: Context): List<Pair<String, String>> {
    val pm: PackageManager = c.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.filter { it.first != c.packageName }.distinctBy { it.first }.sortedBy { it.second }
}

@Composable
fun EditAppScreen(s: AppState, id: String?, pad: PaddingValues, act: Actions) = Page(pad) {
    val old = remember { s.apps.firstOrNull { it.id == id } }
    var pkg by remember { mutableStateOf(old?.pkg) }
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var kind by remember { mutableStateOf(old?.kind ?: Kind.SHOPPING) }
    var guard by remember { mutableStateOf(old?.guard ?: true) }
    var limit by remember { mutableStateOf(old?.monthLimit?.takeIf { it > 0 }?.toString().orEmpty()) }
    var picking by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }

    Title(if (old == null) "앱 추가" else "앱 고치기", Modifier.enter(0, true))
    Row(Modifier.enter(1, true), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        AppIcon(pkg, kind, 54.dp)
        Chunky(if (pkg == null) "폰에 있는 앱에서 고르기" else "다른 앱으로 바꾸기", Modifier.weight(1f)) { picking = true }
    }
    Field("이름", name, Modifier.enter(2, true), number = false) { name = it }
    Column(Modifier.enter(3, true), Arrangement.spacedBy(6.dp)) { Sub("종류"); Chips(Kind.entries, kind, { it.label }, { Icon(Icons.of(it), null, Modifier.size(22.dp), tint = if (it == kind) AmberInk else ui.ink) }) { kind = it } }
    if (pkg != null) Column(Modifier.enter(4, true), Arrangement.spacedBy(6.dp)) { Sub("결제하려고 할 때 자동 팝업"); Chips(listOf(true, false), guard, { if (it) "켜기" else "끄기" }) { guard = it } }
    Field("월 한도(원), 비우면 한도 없음", limit, Modifier.enter(5, true)) { limit = it }
    Chunky("저장", Modifier.fillMaxWidth().enter(6, true), Look.MAIN, 58.dp, 18.sp, name.isNotBlank()) {
        // 목록에서 뺐던 앱을 다시 고르면 새로 만들지 않고 되살린다.
        val base = old ?: s.apps.firstOrNull { it.pkg != null && it.pkg == pkg } ?: PayApp(newId(), "", kind)
        act.save(Screen.Settings, "저장했어요.") { put(base.copy(name = name.trim(), kind = kind, monthLimit = limit.toLongOrNull() ?: 0, pkg = pkg, guard = guard, archived = false)) }
    }
    Row(Modifier.enter(6, true), Arrangement.spacedBy(10.dp)) {
        Chunky("취소", Modifier.weight(1f)) { act.go(Screen.Settings) }
        if (old != null) Chunky("목록에서 빼기", Modifier.weight(1f)) { asking = true }
    }
    if (asking && old != null) Confirm("목록에서 뺄까요? 지난 기록은 남고, 그 앱에서 결제하려고 하면 다시 나타나요. 안 뜨게 하려면 자동 팝업을 끄세요.", "빼기", { asking = false }) { act.save(Screen.Settings, null) { put(old.copy(archived = true)) } }
    if (picking) AppPicker(s.active.filter { it.id != old?.id }.mapNotNull { it.pkg }.toSet(), { picking = false }) { p ->
        picking = false; pkg = p.pkg; name = p.name.take(30)
        Repo.KNOWN[p.pkg]?.let { kind = it.second }
    }
}

@Composable
private fun AppPicker(taken: Set<String>, close: () -> Unit, onPick: (PhoneApp) -> Unit) {
    val c = LocalContext.current
    val list by produceState(emptyList<PhoneApp>()) { value = withContext(Dispatchers.IO) { launchable(c).filter { it.first !in taken }.map { PhoneApp(it.first, it.second) } } }
    AlertDialog(close, { TextButton(close) { Text("닫기", color = ui.ink) } }, title = { Head("어떤 앱인가요?") }, text = {
        LazyColumn(Modifier.heightIn(max = 460.dp)) {
            items(list, { it.pkg }) { a ->
                Row(Modifier.fillMaxWidth().clickable { onPick(a) }.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { AppIcon(a.pkg, Kind.SHOPPING, 38.dp); Text(a.name) }
                HorizontalDivider(color = ui.line)
            }
        }
    })
}

@Composable
fun GuardScreen(on: Boolean, pad: PaddingValues, act: Actions) = Page(pad) {
    val c = LocalContext.current
    Box(Modifier.fillMaxWidth().enter(), Alignment.Center) { Mascot(if (on) Mood.HAPPY else Mood.STOP, 160.dp, lively = false) }
    Title(if (on) "준비 끝! 결제하려고 하면 제가 나타날게요" else "한 번만 허가해 주세요", Modifier.fillMaxWidth().enter(1), align = TextAlign.Center)
    Text(if (on) "배달, 쇼핑, 게임, 웹툰 어떤 앱이든 따로 등록하지 않아도 돼요." else "허가하면 배달, 쇼핑, 게임, 웹툰 어떤 앱이든 결제하려고 할 때 제가 나타나요.", Modifier.enter(2))
    Sub("결제 버튼과 금액을 찾으려고 화면 글자를 읽어요. 비밀번호 칸과 입력 칸은 읽지 않고, 이 앱에는 인터넷 권한이 없어서 폰 밖으로 보낼 수 없어요.", Modifier.enter(2))
    if (!on) {
        Card(Modifier.enter(3)) {
            Text("1. 아래 버튼을 눌러 접근성 설정을 열어요.")
            Text("2. \"설치된 앱\"에서 잠깐만을 찾아 켜요.")
            Sub("\"제한된 설정\"이라고 막히면 폰의 설정 → 애플리케이션 → 잠깐만에서 오른쪽 위 메뉴(⋮)를 눌러 \"제한된 설정 허용\"을 고른 뒤 다시 켜 주세요.")
        }
        Chunky("허가하러 가기", Modifier.fillMaxWidth().enter(4), Look.MAIN, 58.dp, 18.sp) { act.open(Guard.settings(c)) }
        Chunky("나중에 할게요", Modifier.fillMaxWidth().enter(5)) { act.go(Screen.Home) }
        return@Page
    }
    Chunky("홈으로", Modifier.fillMaxWidth().enter(3), Look.MAIN, 58.dp, 18.sp) { act.go(Screen.Home) }
    Chunky("접근성 설정 열기", Modifier.fillMaxWidth().enter(4)) { act.open(Guard.settings(c)) }
    var diag by remember { mutableStateOf(Store.diagOn(c)) }
    var log by remember { mutableStateOf(Store.diagLog(c)) }
    Card(Modifier.enter(5)) {
        Head("팝업이 안 뜨나요?")
        Text("기록을 켜고 그 앱의 결제 화면까지 갔다가 돌아오면, 화면에서 읽은 버튼 글자가 여기에 나와요. 결제 버튼이 있는 화면에서 결제·주문·금액이 들어간 짧은 글자만 남겨요.")
        Chunky(if (diag) "기록 끄고 지우기" else "기록 켜기", Modifier.fillMaxWidth()) { diag = !diag; Store.setDiag(c, diag); log = "" }
        if (diag) {
            Chunky("새로 고침", Modifier.fillMaxWidth()) { log = Store.diagLog(c) }
            SelectionContainer { Sub(log.ifEmpty { "아직 없어요." }) }
            if (log.isNotEmpty()) Chunky("글자 보내기", Modifier.fillMaxWidth()) { act.open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log), null)) }
        }
    }
}
