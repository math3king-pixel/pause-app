package com.jamkkanman.app

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

class Palette(val bg: Color, val card: Color, val field: Color, val ink: Color, val sub: Color, val line: Color, val edge: Color, val bad: Color)

private val Light = Palette(Color(0xFFF3F5F8), Color.White, Color(0xFFEDF0F4), Color(0xFF22252B), Color(0xFF5D6673), Color(0xFFE2E6EC), Color(0xFFD3D9E2), Color(0xFFC5302A))
private val Dark = Palette(Color(0xFF14171C), Color(0xFF20242C), Color(0xFF2B303A), Color(0xFFF1F3F7), Color(0xFFA9B2BF), Color(0xFF323843), Color(0xFF0B0D10), Color(0xFFFF9A92))
val Amber = Color(0xFFFFC933)
val AmberEdge = Color(0xFFDD9F00)
val AmberInk = Color(0xFF2B1F00)
val AmberSub = Color(0xFF594400)
val Mint = Color(0xFF3DDBB0)
val Coral = Color(0xFFFF6B5C)

val LocalPalette = staticCompositionLocalOf { Light }
val ui @Composable get() = LocalPalette.current
val Out = CubicBezierEasing(.2f, .8f, .2f, 1f)
private val Round = FontFamily(Font(R.font.round_bold, FontWeight.Bold), Font(R.font.round_extrabold, FontWeight.ExtraBold))

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) Dark else Light
    val scheme = if (dark) darkColorScheme(primary = Amber, surface = p.card, onSurface = p.ink, surfaceContainerHigh = p.card)
    else lightColorScheme(primary = AmberSub, surface = p.card, onSurface = p.ink, surfaceContainerHigh = p.card)
    // 한글이 낱말 가운데서 끊기지 않게 한다(안드로이드 13부터).
    val text = TextStyle(fontFamily = Round, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 24.sp, color = p.ink, localeList = LocaleList("ko"),
        lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase))
    MaterialTheme(scheme, typography = Typography(bodyMedium = text, labelLarge = text, headlineSmall = text)) { CompositionLocalProvider(LocalPalette provides p, LocalTextStyle provides text, content = content) }
}

fun won(n: Long): String = String.format(Locale.US, "%,d원", n)
fun won(n: Double) = won(n.roundToInt().toLong())

/** 가벼운 진동. true를 넘기면 축하할 때의 진동. */
@Composable
fun rememberTick(): (Boolean) -> Unit {
    val view = LocalView.current
    return remember(view) {
        { good ->
            view.performHapticFeedback(when {
                !good -> HapticFeedbackConstants.KEYBOARD_TAP
                Build.VERSION.SDK_INT >= 30 -> HapticFeedbackConstants.CONFIRM
                else -> HapticFeedbackConstants.LONG_PRESS
            })
        }
    }
}
operator fun ((Boolean) -> Unit).invoke() = this(false)

/** 화면이 열릴 때 [order] 차례로 떠오른다. [push]면 오른쪽에서 밀려 들어온다. */
fun Modifier.enter(order: Int = 0, push: Boolean = false) = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(minOf(order, 6) * 40L); p.animateTo(1f, tween(420, easing = Out)) }
    graphicsLayer {
        alpha = p.value
        val rest = (1 - p.value) * density
        if (push) translationX = 44 * rest else translationY = 18 * rest
    }
}

fun Modifier.pop(wait: Int, from: Float = .4f) = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(wait.toLong()); p.animateTo(1f, spring(.55f, 500f)) }
    graphicsLayer { val s = from + (1 - from) * p.value; scaleX = s; scaleY = s; alpha = p.value.coerceIn(0f, 1f) }
}

@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: TextUnit = 26.sp, align: TextAlign? = null) =
    Text(text, modifier.semantics { heading() }, fontSize = size, lineHeight = size * 1.35f, fontWeight = FontWeight.ExtraBold, textAlign = align)

@Composable
fun Head(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)

@Composable
fun Sub(text: String, modifier: Modifier = Modifier, color: Color = ui.sub) = Text(text, modifier, color = color, fontSize = 14.sp, lineHeight = 21.sp)

/** 0에서 올라가는 금액. */
@Composable
fun CountWon(n: Long, size: TextUnit, modifier: Modifier = Modifier) {
    val v = remember { Animatable(0f) }
    LaunchedEffect(n) { v.animateTo(1f, tween(700, easing = Out)) }
    Text(won((n * v.value.toDouble())), modifier.semantics { contentDescription = won(n) }, fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
}

enum class Look { PLAIN, MAIN, DARK }

/** 두툼한 아랫면이 눌릴 때 사라지는 버튼. */
@Composable
fun Chunky(text: String, modifier: Modifier = Modifier, look: Look = Look.PLAIN, height: Dp = 50.dp, size: TextUnit = 16.sp, enabled: Boolean = true, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val down by animateFloatAsState(if (pressed) 1f else 0f, spring(.45f, 1400f), label = "press")
    val tick = rememberTick()
    val p = ui
    val (face, edge, ink) = when (look) {
        Look.PLAIN -> Triple(p.card, p.edge, p.ink)
        Look.MAIN -> Triple(Amber, AmberEdge, AmberInk)
        Look.DARK -> Triple(AmberInk, Color.Black, Color.White)
    }
    val e = if (look == Look.PLAIN) 4.dp else 5.dp
    Box(
        modifier.graphicsLayer { val s = 1 - .015f * down; scaleX = s; scaleY = s; alpha = if (enabled) 1f else .5f }
            .clickable(touch, null, enabled, role = Role.Button) { tick(); onClick() }
            .heightIn(min = height + e)
            .drawBehind {
                val edgePx = e.toPx(); val r = CornerRadius((height.toPx() * .32f)); val h = this.size.height - edgePx
                drawRoundRect(edge, Offset(0f, edgePx), Size(this.size.width, h), r)
                drawRoundRect(face, Offset(0f, edgePx * down), Size(this.size.width, h), r)
                if (look == Look.PLAIN) drawRoundRect(p.line, Offset(0f, edgePx * down), Size(this.size.width, h), r, Stroke(1.5.dp.toPx()))
            }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, Modifier.offset { IntOffset(0, (e.toPx() * (down - .5f)).roundToInt()) }.padding(vertical = 8.dp), color = ink, fontSize = size,
            fontWeight = if (look == Look.PLAIN) FontWeight.Bold else FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ui.card).padding(20.dp), Arrangement.spacedBy(12.dp), content = content)

/** 꼭 봐야 할 것을 알리는 노란 테두리 상자. */
@Composable
fun Banner(text: String, sub: String?, button: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ui.card).border(3.dp, Amber, RoundedCornerShape(24.dp)).padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Text(text, fontWeight = FontWeight.ExtraBold)
        if (sub != null) Sub(sub)
        Chunky(button, height = 44.dp, onClick = onClick)
    }

/** 채워지며 나타나는 막대. */
@Composable
fun Bar(part: Float, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val v = remember { Animatable(0f) }
    LaunchedEffect(part) { v.animateTo(part.coerceIn(0f, 1f), tween(800, 200, Out)) }
    Box(modifier.fillMaxWidth().heightIn(min = height, max = height).clip(RoundedCornerShape(50)).background(ui.field)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(v.value).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun <T> Chips(items: List<T>, selected: T?, label: (T) -> String, icon: (@Composable (T) -> Unit)? = null, onSelect: (T) -> Unit) {
    val tick = rememberTick()
    val p = ui
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { it ->
            val on = it == selected
            val s by animateFloatAsState(if (on) 1.04f else 1f, spring(.4f, 700f), label = "chip")
            Row(
                Modifier.graphicsLayer { scaleX = s; scaleY = s }.clip(RoundedCornerShape(16.dp)).background(if (on) Amber else p.card)
                    .border(1.5.dp, if (on) AmberEdge else p.line, RoundedCornerShape(16.dp))
                    .selectable(on, role = Role.RadioButton) { tick(); onSelect(it) }.heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                icon?.invoke(it)
                Text(label(it), color = if (on) AmberInk else p.ink, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Bold)
            }
        }
    }
}

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, number: Boolean = true, big: Boolean = false, onChange: (String) -> Unit) =
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Sub(label)
        BasicTextField(
            value, { t -> onChange(if (number) t.filter { it.isDigit() }.take(8) else t.take(30)) },
            Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = LocalTextStyle.current.copy(fontSize = if (big) 28.sp else 17.sp, lineHeight = if (big) 36.sp else 24.sp, fontWeight = if (big) FontWeight.ExtraBold else FontWeight.Bold),
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            singleLine = true, cursorBrush = SolidColor(AmberEdge),
            decorationBox = { inner -> Box(Modifier.clip(RoundedCornerShape(16.dp)).background(ui.card).border(1.5.dp, ui.line, RoundedCornerShape(16.dp)).padding(16.dp, if (big) 16.dp else 14.dp)) { inner() } },
        )
    }

object Icons {
    private fun of(d: String): ImageVector = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()

    val home = of("M4 11.5L12 5l8 6.5V19a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19z")
    val records = of("M6 3.5h12v17l-3-2-3 2-3-2-3 2zM9.5 8.5h5M9.5 12.5h5")
    val week = of("M5 20v-6M12 20V5M19 20v-9")
    val settings = of("M4 7.5h9M18 7.5h2M4 16.5h2M11 16.5h9M13 7.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M6 16.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0")
    private val webtoon = of("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M9 9.500v.01M14.5 8.500v.01M15 13.500v.01M10 14.500v.01")
    private val game = of("M8.5 7h7a5.5 5.5 0 0 1 0 11h-7a5.5 5.5 0 0 1 0-11zM8 10.500v4M6 12.500h4M15.5 11.500v.01M17.5 13.500v.01")
    private val delivery = of("M4 11h16a8 8 0 0 1-16 0zM8 21h8M9 7.500q-1.5-1.5 0-3.500M14 7.500q-1.5-1.5 0-3.5")
    private val shopping = of("M5.5 8h13l1 12.500h-15zM9 10.500V7a3 3 0 0 1 6 0v3.5")
    fun of(k: Kind) = when (k) { Kind.WEBTOON -> webtoon; Kind.GAME -> game; Kind.DELIVERY -> delivery; Kind.SHOPPING -> shopping }
}

/** 폰에 깔린 앱이면 그 앱의 아이콘, 아니면 종류 그림. */
@Composable
fun AppIcon(pkg: String?, kind: Kind, size: Dp = 42.dp) {
    val c = LocalContext.current
    val image by produceState<ImageBitmap?>(null, pkg) { value = pkg?.let { loadIcon(c, it) } }
    val shape = RoundedCornerShape(size / 3)
    image?.let { Image(it, null, Modifier.size(size).clip(shape)) }
        ?: Box(Modifier.size(size).clip(shape).background(ui.field), Alignment.Center) { Icon(Icons.of(kind), null, Modifier.size(size * .57f), tint = ui.ink) }
}

private suspend fun loadIcon(c: Context, pkg: String): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching { c.packageManager.getApplicationIcon(pkg).toBitmap(128, 128).asImageBitmap() }.getOrNull()
}
