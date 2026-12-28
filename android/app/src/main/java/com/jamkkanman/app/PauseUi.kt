package com.jamkkanman.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val WAIT = 10

/** 화면 전체를 한 색으로 덮는다. [reveal]이면 가운데에서 번져 나온다. */
@Composable
private fun Curtain(color: Color, ink: Color, reveal: Boolean, content: @Composable () -> Unit) {
    val r = remember { Animatable(if (reveal) 0f else 1f) }
    LaunchedEffect(Unit) { r.animateTo(1f, tween(500, easing = Out)) }
    Box(Modifier.fillMaxSize().drawBehind {
        if (r.value >= 1f) drawRect(color) else drawCircle(color, hypot(size.width, size.height) * r.value, Offset(size.width / 2, size.height * .55f))
    }) { CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(color = ink), content = content) }
}

/** 결제 전 팝업. */
@Composable
fun PauseScreen(s: AppState, a: Ask, reveal: Boolean, onQuit: () -> Unit, onBuy: () -> Unit) = Curtain(Amber, AmberInk, reveal) {
    var left by remember { mutableIntStateOf(WAIT) }
    val owner = LocalLifecycleOwner.current
    // 화면을 보고 있는 동안에만 센다.
    LaunchedEffect(Unit) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (left > 0) { delay(1000); left-- } } }

    val month = remember(s) { Logic.month(s.payments, a.now) }
    val total = month.sumOf { it.amount }
    val last = Logic.last(s.payments, a.now, a.app.kind)
    val free = Logic.monthDays(s.payments, a.now, s.startedAt).count { it == DayState.FREE }
    val base = Logic.rates(s.baseline)
    val year = when {
        total > 0 -> "이대로면 1년에" to total * 12
        base != null -> "지난 3개월 속도면 1년에" to (base.monthAmount * 12).toLong()
        a.amount != null -> "이만큼 매주 사면 1년에" to a.amount * 52
        else -> null
    }
    val limit = a.app.monthLimit
    val room = limit - month.filter { it.appId == a.app.id }.sumOf { it.amount }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.TopCenter) {
        val face = min(maxWidth * .46f, maxHeight * .25f)
        Column(Modifier.widthIn(max = 480.dp).fillMaxSize().padding(horizontal = 18.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${a.app.name} ${a.app.kind.item}" + (a.amount?.let { ", " + won(it) } ?: ""), Modifier.padding(top = 18.dp, bottom = 6.dp).enter(), fontSize = 17.sp, textAlign = TextAlign.Center)
                Mascot(if (left > 0) Mood.STOP else Mood.SAD, face, Modifier.drop())
                Bubble(Modifier.pop(300, .5f)) {
                    Title(a.phrase, size = 25.sp, align = TextAlign.Center)
                    if (last != null) {
                        val d = Logic.daysBetween(last.at, a.now)
                        Text("마지막 ${a.app.kind.label} 결제는 ${if (d == 0) "오늘" else "${d}일 전"}, ${last.appName} ${won(last.amount)}이에요.", color = Color(0xFF5D6673), fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp).enter(3), Arrangement.spacedBy(10.dp)) {
                    Fact("이번 달 쓴 돈", total, Modifier.weight(1f))
                    if (year != null) Fact(year.first, year.second, Modifier.weight(1f))
                }
                if (limit > 0) Row(Modifier.fillMaxWidth().padding(top = 10.dp).enter(4).clip(RoundedCornerShape(20.dp)).background(Color(0x66FFFFFF)).padding(16.dp, 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("이번 달 한도", fontSize = 14.sp)
                    Text(if (room < 0) won(-room) + " 넘음" else won(room) + " 남음", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text(
                    if (limit > 0 && room >= 0 && (a.amount ?: 0) > room) "이걸 사면 한도를 ${won(a.amount!! - room)} 넘어요." else "이번 달 안 산 날은 ${free}일이에요.",
                    Modifier.padding(vertical = 12.dp).enter(5), textAlign = TextAlign.Center,
                )
            }
            Column(Modifier.padding(top = 10.dp, bottom = 16.dp).enter(2), Arrangement.spacedBy(12.dp)) {
                Chunky("그만둘래요", Modifier.fillMaxWidth(), Look.DARK, 68.dp, 21.sp, onClick = onQuit)
                BuyButton(left, onBuy)
            }
        }
    }
}

@Composable
private fun BuyButton(left: Int, onBuy: () -> Unit) {
    // 1초마다 다음 눈금까지 1초 동안 차오른다.
    val fill = remember { Animatable(0f) }
    LaunchedEffect(left) { fill.animateTo((WAIT - left + 1f).coerceAtMost(WAIT.toFloat()) / WAIT, tween(1000, easing = LinearEasing)) }
    val ready = left == 0
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x40FFFFFF)).clickable(ready, role = Role.Button, onClick = onBuy),
        Alignment.Center,
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fill.value).align(Alignment.CenterStart).background(Color(0x66FFFFFF)))
        Text(if (ready) "그래도 살래요" else "${left}초 뒤에 살 수 있어요", color = if (ready) AmberInk else AmberSub)
    }
}

@Composable
private fun Fact(label: String, n: Long, modifier: Modifier) = Column(modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x66FFFFFF)).padding(14.dp, 12.dp)) {
    Text(label, fontSize = 14.sp, lineHeight = 20.sp)
    CountWon(n, if (n >= 10_000_000) 17.sp else 21.sp)
}

@Composable
private fun Bubble(modifier: Modifier, content: @Composable () -> Unit) = Column(
    modifier.fillMaxWidth().drawBehind {
        val x = size.width / 2; val w = 14.dp.toPx(); val h = 12.dp.toPx()
        drawPath(Path().apply { moveTo(x - w, 1f); lineTo(x, -h); lineTo(x + w, 1f); close() }, Color.White)
    }.clip(RoundedCornerShape(26.dp)).background(Color.White).padding(20.dp, 18.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
) { CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(color = Color(0xFF22252B)), content = content) }

/** 위에서 떨어져 찌부러졌다 펴진다. */
@Composable
private fun Modifier.drop(): Modifier {
    val y = remember { Animatable(-1f) }
    val squash = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        y.animateTo(0f, tween(300, easing = { it * it }))
        squash.animateTo(0f, keyframes { durationMillis = 260; 1f at 80; -.3f at 180 })
    }
    return graphicsLayer {
        translationY = y.value * 1400f
        transformOrigin = TransformOrigin(.5f, 1f)
        scaleX = 1 + .15f * squash.value; scaleY = 1 - .2f * squash.value
    }
}

/** 참았을 때 잠깐 보여 주는 축하 화면. 누르면 바로 넘어간다. */
@Composable
fun SavedScreen(s: AppState, amount: Long?, onDone: () -> Unit) = Curtain(Mint, Color(0xFF06281F), true) {
    val tick = rememberTick()
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) { tick(true); burst.animateTo(1f, tween(1400, easing = LinearEasing)) }
    LaunchedEffect(Unit) { delay(2300); onDone() }
    val n = Logic.week(s.payments, s.pauses, System.currentTimeMillis()).stopped
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "넘기기", onClick = onDone), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val t = burst.value
            val go = Out.transform(t)
            repeat(18) { i ->
                val a = i / 18f * 2 * PI
                val far = (130 + i % 3 * 55).dp.toPx() * go
                val at = center + Offset(cos(a).toFloat() * far, sin(a).toFloat() * far * 1.3f - 40.dp.toPx())
                val fade = ((1 - t) / .3f).coerceIn(0f, 1f)
                drawCircle(Color(0xFFE0A100), 13.dp.toPx(), at, fade)
                drawCircle(Color(0xFFFFD75E), 9.dp.toPx(), at, fade)
            }
        }
        Column(Modifier.safeDrawingPadding().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(Mood.HAPPY, min(this@BoxWithConstraints.maxWidth * .62f, this@BoxWithConstraints.maxHeight * .34f), Modifier.pop(0))
            Spacer(Modifier.height(18.dp))
            Title(if (amount != null && amount > 0) "${won(amount)} 지켰어요!" else "잘 참았어요!", Modifier.pop(120), 34.sp, TextAlign.Center)
            Text("이번 주에 ${maxOf(n, 1)}번 멈췄어요.", Modifier.padding(top = 6.dp).enter(4))
        }
    }
}
