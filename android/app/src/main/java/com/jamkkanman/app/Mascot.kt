package com.jamkkanman.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

enum class Mood { CALM, STOP, HAPPY, SAD }

private val Skin = Color(0xFFFF6B5C)
private val Deep = Color(0xFFE24E41)
private val Frame = Color(0xFF8C2F33)
private val Ink = Color(0xFF3B1613)
private val Gold = Color(0xFFFFE08A)
private val Cheek = Color(0xFFFFB3A6)

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

/** 200×206 칸에 그린 모양들. */
private object Shape {
    val legs = path("M76 180v12M124 180v12")
    val body = path("M46 80C14 112 16 186 100 186s86-74 54-106z")
    val belly = path("M30 140c2 28 24 46 70 46s68-18 70-46c-8 20-32 30-70 30s-62-10-70-30z")
    val clasp = path("M44 84Q100 40 156 84")
    val shine = path("M58 72Q80 58 100 57")
    val downL = path("M33 138q-12 10-8 24")
    val downR = path("M167 138q12 10 8 24")
    val upL = path("M34 130q-20-12-18-38")
    val upR = path("M166 130q20-12 18-38")
    val palmL = path("M40 158q-10 2-14-8")
    val palmR = path("M160 158q10 2 14-8")
    val joy = path("M62 124q12-15 24 0M114 124q12-15 24 0")
    val brows = path("M58 104q9-8 18-7M142 104q-9-8-18-7")
    val smile = path("M90 137q10 9 20 0")
    val pout = path("M91 146q9-8 18 0")
    val laugh = path("M84 134h32q0 21-16 21t-16-21z")
    val tongue = path("M91 150q9-7 18 0-9 8-18 0z")
}

private fun DrawScope.line(p: Path, c: Color, w: Float) = drawPath(p, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
private fun DrawScope.dot(c: Color, x: Float, y: Float, rx: Float, ry: Float = rx) = drawOval(c, Offset(x - rx, y - ry), Size(rx * 2, ry * 2))
private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** 똑딱이 동전지갑 캐릭터 "똑딱이". 누르면 말랑하게 눌린다. */
@Composable
fun Mascot(mood: Mood, width: Dp, modifier: Modifier = Modifier, lively: Boolean = true) {
    val loop = rememberInfiniteTransition(label = "mascot")
    val period = when (mood) { Mood.HAPPY -> if (lively) 620 else 1100; Mood.STOP -> 900; Mood.SAD -> 3000; Mood.CALM -> 2800 }
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(period, easing = LinearEasing)), label = "t")
    val blink by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(3800, easing = LinearEasing)), label = "blink")
    val poke = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val tick = rememberTick()

    Canvas(modifier.width(width).aspectRatio(200f / 206f).pointerInput(Unit) {
        detectTapGestures { tick(); scope.launch { poke.snapTo(1f); poke.animateTo(0f, spring(.3f, Spring.StiffnessMediumLow)) } }
    }) {
        val wave = sin(t * 2 * PI).toFloat()
        val half = sin(t * PI).toFloat()
        var sx = 1f; var sy = 1f; var up = 0f; var tilt = 0f
        when (mood) {
            Mood.HAPPY -> { sx = mix(1.08f, .95f, half); sy = mix(.88f, 1.06f, half); up = -26 * half }
            Mood.SAD -> { sx = mix(1.04f, 1.06f, half); sy = mix(.94f, .9f, half); tilt = -2 * half }
            else -> { sx = mix(1f, 1.025f, half); sy = mix(1f, .97f, half) }
        }
        sx *= 1 + .18f * poke.value; sy *= 1 - .22f * poke.value
        scale(size.width / 200f, Offset.Zero) {
            val shade = if (mood == Mood.HAPPY) mix(1.05f, .65f, half) else 1f
            dot(Color.Black.copy(alpha = .13f), 100f, 197f, 56 * shade, 7 * shade)
            translate(top = up) { rotate(tilt, Offset(100f, 190f)) { scale(sx, sy, Offset(100f, 190f)) { figure(mood, wave, blink) } } }
        }
    }
}

private fun DrawScope.figure(mood: Mood, wave: Float, blink: Float) {
    line(Shape.legs, Deep, 15f)
    when (mood) {
        Mood.HAPPY -> {
            rotate(-8 + 8 * wave, Offset(38f, 145f)) { line(Shape.upL, Deep, 15f) }
            rotate(8 + 8 * wave, Offset(162f, 145f)) { line(Shape.upR, Deep, 15f) }
        }
        Mood.STOP -> {}
        else -> { line(Shape.downL, Deep, 15f); line(Shape.downR, Deep, 15f) }
    }
    drawPath(Shape.body, Skin)
    drawPath(Shape.belly, Deep.copy(alpha = .45f))
    drawPath(Shape.clasp, Skin)
    line(Shape.clasp, Frame, 13f)
    line(Shape.shine, Color.White.copy(alpha = .45f), 4f)
    for (x in listOf(89f, 111f)) { dot(Frame, x, 44f, 14.5f); dot(Gold, x, 44f, 9.5f) }
    for (x in listOf(53f, 147f)) dot(Cheek, x, 141f, 10f, 6.5f)

    val open = if (blink > .94f && (mood == Mood.CALM || mood == Mood.STOP)) .08f else 1f
    scale(1f, open, Offset(100f, 121f)) {
        when (mood) {
            Mood.CALM -> for (x in listOf(74f, 126f)) { dot(Ink, x, 122f, 9f, 11f); dot(Color.White, x + 3, 118f, 3.5f) }
            Mood.STOP -> for ((x, i) in listOf(72f to 73f, 128f to 127f)) { dot(Color.White, x, 120f, 15f); dot(Ink, i, 121f, 8f) }
            Mood.HAPPY -> line(Shape.joy, Ink, 6f)
            Mood.SAD -> {
                for (x in listOf(74f, 126f)) { dot(Ink, x, 122f, 13f); dot(Color.White, x + 4, 117f, 5f); dot(Color.White, x - 4, 127f, 2.5f) }
                line(Shape.brows, Ink, 6f)
            }
        }
    }
    when (mood) {
        Mood.CALM -> line(Shape.smile, Ink, 6f)
        Mood.STOP -> dot(Ink, 100f, 144f, 7f, 8f)
        Mood.HAPPY -> { drawPath(Shape.laugh, Ink); drawPath(Shape.tongue, Color(0xFFFF9D8F)) }
        Mood.SAD -> line(Shape.pout, Ink, 6f)
    }
    if (mood == Mood.STOP) {
        translate(2.5f + 2.5f * wave, -3.5f - 3.5f * wave) { palm(Shape.palmL, 28f) }
        translate(-2.5f + 2.5f * wave, -3.5f + 3.5f * wave) { palm(Shape.palmR, 172f) }
    }
}

private fun DrawScope.palm(arm: Path, x: Float) { line(arm, Deep, 15f); dot(Deep, x, 142f, 21.5f); dot(Color(0xFFFF8274), x, 142f, 16.5f) }
