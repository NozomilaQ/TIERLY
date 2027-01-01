package app.tierly

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt


@OptIn(ExperimentalTextApi::class)
val jakarta = FontFamily(listOf(500, 700, 800).map {
    Font(R.font.jakarta, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
var accent by mutableStateOf(Color(0xFFA08FFF))
@get:kotlin.jvm.JvmName("getAccentConstant")
val Accent: Color get() = accent
var look by mutableStateOf(0)           // 0 standard, 1 neon, 2 minimal
var hazeTint by mutableStateOf(0L)      // background colour of the open board
val OnAccent = Color(0xFF130D33)
val Ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

fun soft(r: Int): Int = when (look) { 1 -> r * 6 / 10; 2 -> r * 4 / 10; else -> r * 11 / 10 }
fun pill() = if (look == 0) CircleShape else RoundedCornerShape(if (look == 1) 14.dp else 10.dp)
class Skin(val dark: Boolean) {
    val bg = if (look == 1 && dark) Color(0xFF030306) else lerp(if (dark) Color(0xFF0B0A12) else Color(0xFFF5F4FA), accent, if (look == 2) .04f else .07f)
    val fg = if (dark) Color(0xFFF4F3FA) else Color(0xFF17151F)
    val mut = if (dark) Color(0xFFAAA8BD) else Color(0xFF5D5A70)
    val solid = if (dark) Color(0xFF171524) else Color.White
    val glass = if (dark) Color(0x1C968CC8) else Color(0x8CFFFFFF)
    val line = if (dark) Color(0x26CDC4FF) else Color(0xE6FFFFFF)
    val hi = if (dark) Color(0x24FFFFFF) else Color.White
    val shadow = if (dark) Color(0x73000000) else Color(0x295A5096)
    val button = accent.copy(alpha = if (look == 2) .12f else .17f).compositeOver(if (dark) Color(0x14FFFFFF) else Color(0xB3FFFFFF))
    val pane = if (look == 2) lerp(if (dark) Color(0xFF17161E) else Color.White, accent, .06f) else accent.copy(alpha = .09f).compositeOver(if (dark) Color(0xB21A1922) else Color(0xC2FFFFFF))       // panels over blurred content
    val rim = Brush.verticalGradient(when (look) {
        1 -> listOf(accent.copy(alpha = .9f), accent.copy(alpha = .25f))
        2 -> listOf(Color.Transparent, Color.Transparent)
        else -> listOf(accent.copy(alpha = .22f), Color.Transparent, accent.copy(alpha = .08f))
    })
}
val LocalSkin = staticCompositionLocalOf { Skin(true) }

@Composable
fun Txt(s: String, size: Int = 16, weight: Int = 500, color: Color = LocalSkin.current.fg, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) =
    BasicText(s, modifier, TextStyle(color = color, fontSize = size.sp, fontFamily = jakarta, fontWeight = FontWeight(weight)), maxLines = lines)

// Soft shadow drawn only outside the shape, so translucent glass stays clean.
fun Modifier.glow(color: Color, r: Dp, blur: Dp = 28.dp, dy: Dp = 8.dp) = if (look == 2) this else drawWithCache {
    val shape = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(r.toPx()))) }
    val p = android.graphics.Paint()
    p.color = color.toArgb()
    p.maskFilter = android.graphics.BlurMaskFilter(blur.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
    onDrawBehind {
        clipPath(shape, ClipOp.Difference) {
            drawIntoCanvas { it.nativeCanvas.drawRoundRect(0f, dy.toPx(), size.width, size.height + dy.toPx(), r.toPx(), r.toPx(), p) }
        }
    }
}

@Composable
fun Modifier.glass(r: Int, tint: Color? = null): Modifier {
    val s = LocalSkin.current
    val shape = RoundedCornerShape(soft(r).dp)
    val brush = if (tint != null) Brush.linearGradient(listOf(tint.copy(alpha = .24f).compositeOver(s.glass), tint.copy(alpha = .07f).compositeOver(s.glass)))
    else Brush.verticalGradient(listOf(s.pane.copy(alpha = .46f), s.pane.copy(alpha = .34f)))
    return glow(s.shadow.copy(alpha = s.shadow.alpha * .7f), soft(r).dp).clip(shape).background(brush).then(if (look == 1 && tint != null) Modifier.border(2.dp, tint, shape) else Modifier.border(1.dp, s.rim, shape))
}

@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier = clickable(remember { MutableInteractionSource() }, null) { buzz(0); onClick() }

@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) .94f else 1f, spring(.65f, 320f), label = "press")
    return graphicsLayer { scaleX = k; scaleY = k }.clickable(src, null) { buzz(0); onClick() }
}

@Composable
fun Modifier.rise(i: Int, from: Int = 18): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(55L * minOf(i, 4)); a.animateTo(1f, tween(700, easing = Ease)) }
    return graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1 - a.value) * from.dp.toPx() }
}

@Composable
fun Icon(d: String, w: Float = 2.4f, color: Color = LocalSkin.current.fg, box: Int = 24, extra: DrawScope.() -> Unit = {}) {
    val path = remember(d) { PathParser().parsePathString(d).toPath() }
    Canvas(Modifier.size(box.dp)) {
        scale(size.width / 24f, Offset.Zero) {
            drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            extra()
        }
    }
}
@Composable
fun Logo() = Canvas(Modifier.size(44.dp)) {
    scale(size.width / 56f, Offset.Zero) {
        drawRoundRect(Color(0xFF1D1A30), size = Size(56f, 56f), cornerRadius = CornerRadius(18f))
        rotate(14f, Offset(28.5f, 20.5f)) { drawRoundRect(Accent, Offset(17f, 9f), Size(23f, 23f), CornerRadius(7f)) }
        drawPath(PathParser().parsePathString("M13 33v4a9 9 0 0 0 9 9h12a9 9 0 0 0 9-9v-4").toPath(), Color(0xFFFFC447), style = Stroke(5f, cap = StrokeCap.Round))
    }
}

@Composable
fun Title() {
    val s = LocalSkin.current
    val x = -700f + (clock % 7f) / 7f * 1800f
    BasicText("Tierly", style = TextStyle(brush = Brush.linearGradient(listOf(s.fg, Accent, Color(0xFFFF7FB4), s.fg), Offset(x, 0f), Offset(x + 450f, 80f)),
        fontSize = 34.sp, fontFamily = jakarta, fontWeight = FontWeight(800), letterSpacing = (-1.5).sp))
}

fun hued(c: Long, by: Float): Color {
    val f = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toInt(), f)
    f[0] = (f[0] + by) % 360f
    return Color(android.graphics.Color.HSVToColor(f))
}

@Composable
fun Haze() {
    if (look == 2) return
    val dim = if (LocalSkin.current.dark) 1f else .6f
    LaunchedEffect(Unit) {
        var last = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            clock += (now - last) / 1000f
            last = now
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        fun layer(p: Float, hue: Float, blobs: List<Triple<Long, Float, Float>>) =
            translate(size.width * (-.12f + .2f * p), size.height * (-.05f + .12f * p)) {
                rotate(-10f + 28f * p) {
                    scale(1f + .18f * p) {
                        blobs.forEach { (c, x, y) ->
                            val o = Offset(size.width * x, size.height * y)
                            val col = (if (hazeTint != 0L) Color(hazeTint) else lerp(hued(c, hue), Accent, .6f)).copy(alpha = (c ushr 24) / 255f * dim * (if (look == 1) .4f else 1f))
                            drawCircle(Brush.radialGradient(listOf(col, col.copy(alpha = 0f)), o, size.width * .75f), size.width * .75f, o)
                        }
                    }
                }
            }
        val a = (1f - kotlin.math.cos(clock * 3.1416f / 14f)) / 2f
        val b = (1f + kotlin.math.cos(clock * 3.1416f / 19f)) / 2f
        val h = (clock * 360f / 22f) % 360f
        layer(a, h, listOf(Triple(0x66A08FFF, .2f, .2f), Triple(0x44FF5D9E, .85f, .15f), Triple(0x4435C9B0, .6f, .82f)))
        layer(b, 0f, listOf(Triple(0x4D55A8FF, .82f, .45f), Triple(0x33FFC447, .15f, .72f)))
    }
}

@Composable
fun Pill(modifier: Modifier = Modifier, main: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    val skin = LocalSkin.current
    val look = Modifier.clip(pill()).background(if (main) Accent.copy(alpha = if (look == 1) .8f else .92f) else skin.button).border(if (look == 1) 1.5.dp else 1.dp, skin.rim, pill())
    Box(modifier.press(onClick).heightIn(min = 48.dp).then(look), Alignment.Center) { content() }
}

/** Blurs whatever was recorded into [content] behind a bar. */
@Composable
fun frostedUnder(content: androidx.compose.ui.graphics.layer.GraphicsLayer, origin: Offset, corner: Dp = 36.dp): Modifier {
    val frost = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    val fill = LocalSkin.current.pane
    return Modifier.onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        val shape = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(corner.toPx()))) }
        frost.record { translate(origin.x - at.x, origin.y - at.y) { drawLayer(content) } }
        frost.renderEffect = BlurEffect(11.dp.toPx(), 11.dp.toPx(), TileMode.Clamp)
        clipPath(shape) {
            drawLayer(frost)
            drawRect(fill)
        }
    }
}

@Composable
fun BoxScope.Bar(under: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp, 16.dp).widthIn(max = 616.dp).fillMaxWidth()
        .rise(0, 100).glow(LocalSkin.current.shadow, 36.dp).then(under).border(1.dp, LocalSkin.current.rim, RoundedCornerShape(36.dp)).padding(8.dp), Arrangement.spacedBy(8.dp), content = content)

@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().then(modifier).statusBarsPadding().verticalScroll(rememberScrollState()).padding(12.dp, 24.dp),
    Arrangement.spacedBy(8.dp), content = content)

@Composable
fun Sheet(title: String, onClose: () -> Unit, cancel: Boolean = true, ok: String? = null, onOk: () -> Unit = {}, body: @Composable ColumnScope.() -> Unit) {
    val s = LocalSkin.current
    val a = remember { Animatable(.86f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(.7f, 280f)) }
    BackHandler(onBack = onClose)
    val shape = RoundedCornerShape(soft(34).dp)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (s.dark) .28f else .14f)).pointerInput(Unit) { detectTapGestures { onClose() } }
        .statusBarsPadding().navigationBarsPadding().imePadding().padding(22.dp), Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer { scaleX = a.value; scaleY = a.value }.glow(s.shadow, 34.dp, 30.dp)
            .clip(shape).background(s.pane).border(1.dp, s.rim, shape).pointerInput(Unit) { detectTapGestures { } }
            .verticalScroll(rememberScrollState()).padding(18.dp), Arrangement.spacedBy(12.dp)) {
            Txt(title, 21, 800)
            body()
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                if (cancel) Pill(Modifier.weight(1f), onClick = onClose) { Txt(tr("Cancel", "Отмена"), 14, modifier = Modifier.padding(horizontal = 8.dp)) }
                Pill(Modifier.weight(1f), main = true, onClick = { onOk(); onClose() }) { Txt(ok ?: tr("OK", "ОК"), 14, 800, OnAccent, Modifier.padding(8.dp, 4.dp)) }
            }
        }
    }
}

@Composable
fun Input(v: String, on: (String) -> Unit, hint: String, modifier: Modifier = Modifier.fillMaxWidth(), boxed: Boolean = true, lines: Int = 1, search: (() -> Unit)? = null) {
    val s = LocalSkin.current
    val style = TextStyle(color = s.fg, fontSize = if (boxed) 16.sp else 18.sp, fontFamily = jakarta, fontWeight = FontWeight(if (boxed) 500 else 800))
    BasicTextField(v, on, modifier, singleLine = lines == 1, maxLines = lines,
        keyboardOptions = if (search != null) KeyboardOptions(imeAction = ImeAction.Search) else KeyboardOptions.Default,
        keyboardActions = KeyboardActions(onSearch = { search?.invoke() }), textStyle = style, cursorBrush = SolidColor(Accent), decorationBox = { inner ->
        val look = if (boxed) Modifier.clip(RoundedCornerShape(16.dp)).background(s.button).border(1.dp, s.rim, RoundedCornerShape(16.dp)).padding(14.dp) else Modifier.padding(8.dp)
        Box(look) {
            if (v.isEmpty()) Txt(hint, color = s.mut)
            inner()
        }
    })
}

@Composable
fun Check(label: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().tap { set(!on) }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
    Txt(label, modifier = Modifier.weight(1f))
    Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (on) Accent else LocalSkin.current.glass)
        .border(1.dp, Accent, RoundedCornerShape(7.dp)), Alignment.Center) { if (on) Icon("M5 12l5 5 9-10", 3f, OnAccent, 18) }
}

@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Txt(title, 13, 800, Accent, Modifier.padding(start = 18.dp, top = 8.dp))
    Column(Modifier.fillMaxWidth().rise(2).glass(34).padding(vertical = 4.dp), content = content)
}

@Composable
fun Line(label: String, value: String = "", toggle: Boolean? = null, onSwitch: (() -> Unit)? = null, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().press(onClick).height(56.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        val mut = LocalSkin.current.mut
        Txt(label, modifier = Modifier.weight(1f))
        if (toggle == null) {
            Txt(value, 13, color = mut, modifier = Modifier.padding(end = 8.dp))
            Icon("M9 5l7 7-7 7", 3f, Accent, 18)
        } else {
            val track by animateColorAsState(if (toggle) Accent else Color(0xFF4A4858), label = "track")
            val x by animateDpAsState(if (toggle) 20.dp else 0.dp, spring(.7f, 280f), label = "knob")
            Box(Modifier.size(50.dp, 30.dp).clip(CircleShape).background(track).then(if (onSwitch != null) Modifier.tap(onSwitch) else Modifier).padding(3.dp)) {
                Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(Color.White))
            }
        }
    }

val cache = mutableMapOf<String, ImageBitmap>()

@Composable
fun Thumb(path: String, w: Int, h: Int, modifier: Modifier = Modifier, r: Int = 13, mark: Boolean = false) {
    val need = (h * LocalDensity.current.density).toInt()
    val id = "$path@$need"
    var img by remember(id) { mutableStateOf(cache[id]) }
    LaunchedEffect(id) {
        if (img == null) img = withContext(Dispatchers.IO) {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(path, o)
            o.inSampleSize = 1
            while (o.outHeight / (o.inSampleSize * 2) >= need) o.inSampleSize *= 2
            o.inJustDecodeBounds = false
            android.graphics.BitmapFactory.decodeFile(path, o)?.asImageBitmap()
        }?.also {
            cache[id] = it
            cache[path] = it
        }
    }
    Box(modifier.size(w.dp, h.dp).clip(RoundedCornerShape(soft(r).dp)).background(Color(0xFF655B9B))) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (mark) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(9.dp).clip(CircleShape).background(Accent))
    }
}

@Composable
fun Tag(t: Tier, modifier: Modifier) = Box(modifier.glow(Color(t.color).copy(alpha = .45f), 18.dp, 10.dp, 3.dp)
    .clip(RoundedCornerShape(soft(18).dp)).background(Color(t.color).copy(alpha = if (look == 1) .18f else 1f)).border(if (look == 1) 2.dp else 0.dp, if (look == 1) Color(t.color) else Color.Transparent, RoundedCornerShape(soft(18).dp)), Alignment.Center) { Txt(t.name, 16, 800, if (look == 1) Color(t.color) else Color(ink(t.color)), lines = 1) }

@Composable
fun Choice(options: List<String>, selected: Int, set: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(LocalSkin.current.glass).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, label ->
            val chosen = selected == i
            val color by animateColorAsState(if (chosen) Accent else Color.Transparent, label = "choice")
            Box(Modifier.weight(1f).press { set(i) }.clip(CircleShape).background(color).padding(vertical = 10.dp, horizontal = 4.dp), Alignment.Center) {
                Txt(label, 12, 700, if (chosen) OnAccent else LocalSkin.current.fg, lines = 1)
            }
        }
    }

// The card from the icon drops into the tray, then the app opens.
@Composable
fun Splash(done: () -> Unit) {
    val s = LocalSkin.current
    val tray = remember { Animatable(0f) }
    val fall = remember { Animatable(0f) }
    val word = remember { Animatable(0f) }
    val out = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        tray.animateTo(1f, tween(420, easing = Ease))
        launch { delay(260); buzz(1); word.animateTo(1f, tween(420, easing = Ease)) }
        fall.animateTo(1f, spring(.55f, 130f))
        delay(150)
        out.animateTo(1f, tween(420, easing = Ease))
        done()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - out.value; scaleX = 1f + .18f * out.value; scaleY = 1f + .18f * out.value }
        .background(s.bg).pointerInput(Unit) { }.clickable(remember { MutableInteractionSource() }, null) { }, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Canvas(Modifier.size(168.dp)) {
                scale(size.width / 56f, Offset.Zero) {
                    val f = fall.value
                    val glow = Brush.radialGradient(listOf(Accent.copy(alpha = .45f * tray.value), Color.Transparent), Offset(28f, 28f), 46f)
                    drawCircle(glow, 46f, Offset(28f, 28f))
                    translate(0f, -70f * (1f - f)) {
                        rotate(-166f + 180f * f, Offset(28.5f, 20.5f)) { drawRoundRect(Accent, Offset(17f, 9f), Size(23f, 23f), CornerRadius(7f)) }
                    }
                    val full = PathParser().parsePathString("M13 33v4a9 9 0 0 0 9 9h12a9 9 0 0 0 9-9v-4").toPath()
                    val part = Path()
                    val measure = PathMeasure()
                    measure.setPath(full, false)
                    measure.getSegment(0f, measure.length * tray.value, part, true)
                    translate(0f, (f - 1f).coerceAtLeast(0f) * 18f) {
                        drawPath(part, Color(0xFFFFC447), style = Stroke(5f, cap = StrokeCap.Round))
                    }
                }
            }
            Txt("Tierly", 40, 800, modifier = Modifier.graphicsLayer { alpha = word.value; translationY = (1f - word.value) * 24.dp.toPx() })
        }
    }
}

@Composable
fun BottomSheet(title: String, onClose: () -> Unit, onOk: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val skin = LocalSkin.current
    val up = remember { Animatable(1f) }
    LaunchedEffect(Unit) { up.animateTo(0f, spring(.85f, 220f)) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color(0x88000000)).tap(onClose), Alignment.BottomCenter) {
        Column(Modifier.graphicsLayer { translationY = up.value * size.height }.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(skin.pane).border(1.dp, skin.rim, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp))
            .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().imePadding().padding(18.dp), Arrangement.spacedBy(10.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(CircleShape).background(skin.mut))
            Txt(title, 22, 800)
            body()
            Pill(Modifier.fillMaxWidth(), main = true, onClick = { onOk(); onClose() }) { Txt(tr("Done", "Готово"), 16, 800, OnAccent) }
        }
    }
}
