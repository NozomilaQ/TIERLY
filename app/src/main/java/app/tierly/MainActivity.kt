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

var ru by mutableStateOf(false)
var shared by mutableStateOf<List<android.net.Uri>>(emptyList())
var loading by mutableStateOf(false)      // a template is downloading
var incoming by mutableStateOf<android.net.Uri?>(null)   // a shared board waiting to be added
var clock by mutableStateOf(0f)             // one clock for the background and the title
val tierRects = mutableMapOf<Int, Rect>()
val cardRects = mutableMapOf<String, Rect>()
var buzz: (Int) -> Unit = {}
fun tr(en: String, r: String) = if (ru) r else en
fun plural(n: Int, en: String, one: String, few: String, many: String) = "$n " +
    if (!ru) en + (if (n == 1) "" else "s")
    else if (n % 10 == 1 && n % 100 != 11) one else if (n % 10 in 2..4 && n % 100 !in 12..14) few else many
fun meta(b: Board, date: Boolean = true) = plural(b.items.size, "item", "картинка", "картинки", "картинок") + " · " +
    plural(b.tiers.size, "tier", "тир", "тира", "тиров") +
    if (date) " · " + SimpleDateFormat("d MMM", if (ru) Locale("ru") else Locale.ENGLISH).format(Date(b.date)) else ""

@OptIn(ExperimentalTextApi::class)
val jakarta = FontFamily(listOf(500, 700, 800).map {
    Font(R.font.jakarta, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})
val Accent = Color(0xFFA08FFF)
val OnAccent = Color(0xFF130D33)
val Ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

class Skin(val dark: Boolean) {
    val bg = if (dark) Color(0xFF090812) else Color(0xFFF1F0F8)
    val fg = if (dark) Color(0xFFF4F3FA) else Color(0xFF17151F)
    val mut = if (dark) Color(0xFFAAA8BD) else Color(0xFF5D5A70)
    val solid = if (dark) Color(0xFF171524) else Color.White
    val glass = if (dark) Color(0x1C968CC8) else Color(0x8CFFFFFF)
    val line = if (dark) Color(0x26CDC4FF) else Color(0xE6FFFFFF)
    val hi = if (dark) Color(0x24FFFFFF) else Color.White
    val shadow = if (dark) Color(0x73000000) else Color(0x295A5096)
    val button = if (dark) Color(0x2BFFFFFF) else Color(0xCCFFFFFF)
    val pane = if (dark) Color(0xB81C1B24) else Color(0xC2FFFFFF)       // panels over blurred content
    val rim = Brush.verticalGradient(if (dark) listOf(Color(0x52FFFFFF), Color(0x0DFFFFFF), Color(0x0DFFFFFF), Color(0x38FFFFFF))
        else listOf(Color.White, Color(0x66FFFFFF), Color(0x66FFFFFF), Color.White))
}
val LocalSkin = staticCompositionLocalOf { Skin(true) }

@Composable
fun Txt(s: String, size: Int = 16, weight: Int = 500, color: Color = LocalSkin.current.fg, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) =
    BasicText(s, modifier, TextStyle(color = color, fontSize = size.sp, fontFamily = jakarta, fontWeight = FontWeight(weight)), maxLines = lines)

// Soft shadow drawn only outside the shape, so translucent glass stays clean.
fun Modifier.glow(color: Color, r: Dp, blur: Dp = 18.dp, dy: Dp = 8.dp) = drawWithCache {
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
    val shape = RoundedCornerShape(r.dp)
    val brush = if (tint != null) Brush.linearGradient(listOf(tint.copy(alpha = .24f).compositeOver(s.glass), tint.copy(alpha = .07f).compositeOver(s.glass)))
    else Brush.verticalGradient(listOf(s.pane.copy(alpha = .46f), s.pane.copy(alpha = .34f)))
    return glow(s.shadow, r.dp).clip(shape).background(brush).border(1.dp, s.rim, shape)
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
@Composable fun BackIcon() = Icon("M15 5l-7 7 7 7", 3f)
@Composable fun GearIcon() {
    val c = LocalSkin.current.fg
    Icon("M12 2.5V4M12 20v1.5M2.5 12H4M20 12h1.5M5.3 5.3l1 1M17.7 17.7l1 1M5.3 18.7l1-1M17.7 6.3l1-1", 3f, box = 26) {
        drawCircle(c, 7f, Offset(12f, 12f), style = Stroke(2f))
        drawCircle(c, 2.8f, Offset(12f, 12f), style = Stroke(2f))
    }
}
@Composable fun DotsIcon() {
    val c = LocalSkin.current.fg
    Icon("M0 0", 0f, Color.Transparent) { listOf(5f, 12f, 19f).forEach { drawCircle(c, 2.2f, Offset(it, 12f)) } }
}

@Composable
fun Logo() = Canvas(Modifier.size(56.dp)) {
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
        fontSize = 44.sp, fontFamily = jakarta, fontWeight = FontWeight(800), letterSpacing = (-1.5).sp))
}

fun hued(c: Long, by: Float): Color {
    val f = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toInt(), f)
    f[0] = (f[0] + by) % 360f
    return Color(android.graphics.Color.HSVToColor(f))
}

@Composable
fun Haze() {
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
                            val col = hued(c, hue).copy(alpha = (c ushr 24) / 255f * dim)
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
    val look = Modifier.clip(CircleShape).background(if (main) Accent.copy(alpha = .9f) else skin.button).border(1.dp, skin.rim, CircleShape)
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
    val shape = RoundedCornerShape(34.dp)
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
    Txt(title, 13, 700, LocalSkin.current.mut, Modifier.padding(start = 18.dp, top = 8.dp))
    Column(Modifier.fillMaxWidth().rise(2).glass(34).padding(vertical = 4.dp), content = content)
}

@Composable
fun Line(label: String, value: String = "", toggle: Boolean? = null, onSwitch: (() -> Unit)? = null, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().press(onClick).height(56.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        val mut = LocalSkin.current.mut
        Txt(label, modifier = Modifier.weight(1f))
        if (toggle == null) {
            Txt(value, 13, color = mut, modifier = Modifier.padding(end = 8.dp))
            Icon("M9 5l7 7-7 7", 3f, mut, 18)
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
    var img by remember(path) { mutableStateOf(cache[path]) }
    LaunchedEffect(path) {
        if (img == null) img = withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }?.also { cache[path] = it }
    }
    Box(modifier.size(w.dp, h.dp).clip(RoundedCornerShape(r.dp)).background(Color(0xFF655B9B))) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (mark) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(9.dp).clip(CircleShape).background(Accent))
    }
}

@Composable
fun Tag(t: Tier, modifier: Modifier) = Box(modifier.glow(Color(t.color).copy(alpha = .45f), 18.dp, 10.dp, 3.dp)
    .clip(RoundedCornerShape(18.dp)).background(Color(t.color)), Alignment.Center) { Txt(t.name, 16, 800, Color(ink(t.color)), lines = 1) }

@Composable
fun BoardCard(b: Board, i: Int, max: Int, toggle: () -> Unit, open: (Float) -> Unit, menu: () -> Unit) {
    var centre by remember { mutableStateOf(0f) }
    val info: @Composable (@Composable () -> Unit) -> Unit = { lead ->
        Row(Modifier.padding(8.dp, 6.dp, 4.dp, 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            lead()
            Column(Modifier.weight(1f).press { open(centre) }) {
                Txt(b.name, 19, 800)
                Txt(meta(b), 12, color = LocalSkin.current.mut)
            }
            Pill(Modifier.size(48.dp), onClick = menu) { DotsIcon() }
        }
    }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { centre = it.boundsInRoot().center.y; cardRects[b.id] = it.boundsInRoot() }.rise(i + 2).glass(40).tap(toggle).padding(12.dp)) {
        AnimatedContent(b.closed, transitionSpec = {
            (fadeIn(tween(420, 90)) + scaleIn(tween(420, 90), .96f)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) { _, _ -> spring(.88f, 160f) }
        }, label = "card") { closed ->
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (!closed) {
                    b.tiers.forEachIndexed { n, t ->
                        val mine = b.items.filter { it.tier == n }
                        Row(Modifier.fillMaxWidth().glass(24, Color(t.color)).padding(5.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                            Tag(t, Modifier.size(40.dp))
                            mine.take(max).forEach { Thumb(it.path, 30, 38) }
                            if (mine.size > max) Txt("+${mine.size - max}", 13, color = LocalSkin.current.mut)
                        }
                    }
                    info {}
                } else {
                    info {
                        Box(Modifier.size(62.dp, 60.dp)) {
                            repeat(3) { n ->
                                val m = Modifier.offset((n * 13).dp, if (n == 1) 4.dp else 8.dp).graphicsLayer { rotationZ = n * 10f - 10f }
                                val item = b.items.getOrNull(n)
                                if (item != null) Thumb(item.path, 36, 48, m, 10)
                                else Box(m.size(36.dp, 48.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF655B9B)))
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(8.dp).height(6.dp), Arrangement.spacedBy(3.dp)) {
                        b.tiers.forEachIndexed { n, t ->
                            val count = b.items.count { it.tier == n }
                            Box(Modifier.weight(if (count == 0) .3f else count.toFloat()).fillMaxHeight().clip(CircleShape).background(Color(t.color)))
                        }
                    }
                }
            }
        }
    }
}

// Animates an item from its previous place (also across rows) and pops in new ones.
@Composable
fun Modifier.flip(id: String, memory: MutableMap<String, Offset>, scroll: ScrollState, moving: Boolean): Modifier {
    val off = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val born = remember { Animatable(if (id in memory) 1f else .3f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { born.animateTo(1f, spring(.7f, 180f)) }
    if (!moving) {
        SideEffect { memory.remove(id) }
        return graphicsLayer { scaleX = born.value; scaleY = born.value }
    }
    return onGloballyPositioned {
        val p = it.positionInRoot() + Offset(0f, scroll.value.toFloat())
        val old = memory.put(id, p)
        if (old != null && (old - p).getDistance() > 2f) scope.launch {
            off.snapTo(old - p)
            off.animateTo(Offset.Zero, spring(.8f, 170f))
        }
    }.offset { off.value.round() }.graphicsLayer { scaleX = born.value; scaleY = born.value }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Cells(tray: Boolean, content: @Composable () -> Unit) {
    val base = Modifier.fillMaxWidth().padding(start = 54.dp).heightIn(min = 60.dp)
    if (tray) Row(base.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { content() }
    else FlowRow(base, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { content() }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun BoardScreen(b: Board, titles: Boolean, back: () -> Unit, change: (Board) -> Unit, share: () -> Unit, rename: (Int) -> Unit, edit: () -> Unit, skipped: () -> Unit, duel: () -> Unit, view: (Item) -> Unit,
    guard: Boolean, ask: (@Composable () -> Unit) -> Unit, close: () -> Unit) {
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    var show by remember { mutableStateOf(false) }
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val dp = LocalDensity.current.density
    val latest by rememberUpdatedState(b)
    val scroll = rememberScrollState()
    val rows = tierRects
    val spots = remember { mutableMapOf<String, Rect>() }
    val memory = remember { mutableMapOf<String, Offset>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var height by remember { mutableStateOf(0) }
    var drag by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var pos by remember { mutableStateOf(Offset.Zero) }
    var angle by remember { mutableStateOf(0f) }
    var hot by remember { mutableStateOf<Int?>(null) }
    var sel by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(true) }
    var moves by remember { mutableStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        scope.launch {
            val added = withContext(Dispatchers.IO) { uris.mapNotNull { importImage(c, it) } }
            val fresh = withContext(Dispatchers.IO) { unseen(latest.items, added) }
            change(latest.copy(items = latest.items + fresh))
            if (fresh.size < added.size) Toast.makeText(c, tr("Duplicates skipped: ", "Повторы пропущены: ") + (added.size - fresh.size), Toast.LENGTH_SHORT).show()
            if (added.size < uris.size) skipped()
        }
    }
    fun rowAt(p: Offset): Int? = if (rows[-1]?.contains(p) == true) -1 else rows.entries.find { it.value.contains(p) }?.key
    fun move(id: String, tier: Int) {
        val item = latest.items.find { it.id == id } ?: return
        sel = null
        moves++
        buzz(2)
        change(latest.copy(items = latest.items - item + item.copy(tier = tier)))
    }
    fun release() {
        val id = drag ?: return
        drag = null
        hot = null
        if (guard) sel = null
        val item = latest.items.find { it.id == id } ?: return
        memory[id] = Offset(pos.x - 26 * dp, pos.y - 14 * dp + scroll.value)
        moves++
        val row = rowAt(finger) ?: return
        if (row == -1 && item.tier == -1) return
        if (spots[id]?.inflate(4 * dp)?.contains(finger) == true) return
        val from = latest.items.indexOf(item)
        val rest = latest.items - item
        val before = rest.indexOfFirst { spots[it.id]?.contains(finger) == true }
        if (before < 0 && row == item.tier) return
        val at = if (before < 0) rest.size else if (row == item.tier && before >= from) before + 1 else before
        buzz(2)
        change(latest.copy(items = rest.take(at) + item.copy(tier = row) + rest.drop(at)))
    }
    // Same spring and pendulum as the web version.
    LaunchedEffect(drag) {
        if (drag == null) { hot = null; return@LaunchedEffect }
        var v = Offset.Zero
        var va = 0f
        while (true) {
            withFrameNanos { }
            if (drag == null) break       // no highlight after the finger is up
            v = (v + (finger - pos) * .16f) * .7f
            pos += v
            va = (va + ((-v.x / dp * 2.4f).coerceIn(-55f, 55f) - angle) * .09f) * .9f
            angle += va
            if (finger.y - origin.y < 90 * dp) scroll.scrollBy(-10 * dp) else if (finger.y - origin.y > height - 120 * dp) scroll.scrollBy(10 * dp)
            val over = rowAt(finger)
            if (over != hot) { hot = over; if (over != null) buzz(0) }
        }
    }
    val content = rememberGraphicsLayer()
    val frosted = frostedUnder(content, origin)
    val loose = b.items.any { it.tier < 0 } || sel != null
            val tierRow: @Composable (Int) -> Unit = { n ->
                val t = b.tiers.getOrNull(n) ?: Tier("?", 0xFF888888)
                val color = Color(t.color)
                key(n) {
                    DisposableEffect(Unit) { onDispose { rows.remove(n) } }
                    val k by animateFloatAsState(if (hot == n) 1.025f else 1f, spring(.72f, 220f), label = "row")
                    val shine = if (hot == n) Modifier.glow(color.copy(alpha = .5f), 24.dp, 24.dp, 0.dp) else Modifier
                    val edge = if (hot == n) Modifier.border(2.dp, color, RoundedCornerShape(24.dp)) else Modifier
                    Box(Modifier.fillMaxWidth().rise(n + 1).graphicsLayer { scaleX = k; scaleY = k }.onGloballyPositioned { rows[n] = it.boundsInRoot() }
                        .then(shine).glass(24, color).then(edge).tap { sel?.let { move(it, n) } }.animateContentSize(spring(.88f, 160f)).padding(5.dp)) {
                        Cells(n < 0) {
                            b.items.filter { it.tier == n }.forEach { item ->
                                key(item.id, moves) {
                                    val chosen = if (sel == item.id || picked?.contains(item.id) == true) Modifier.glow(Accent.copy(alpha = .55f), 13.dp, 14.dp, 6.dp).border(3.dp, Accent, RoundedCornerShape(13.dp)) else Modifier
                                    Thumb(item.path, 46, 60, Modifier
                                        .onGloballyPositioned { spots[item.id] = it.boundsInRoot() }
                                        .flip(item.id, memory, scroll, n >= 0)
                                        .graphicsLayer {
                                            alpha = if (drag == item.id) .25f else 1f
                                            translationY = if (sel == item.id) -4.dp.toPx() else 0f
                                        }
                                        .then(chosen)
                                        .pointerInput(item.id, guard, sel == item.id, picked != null) {
                                            if (picked != null || (guard && sel != item.id)) return@pointerInput
                                            if (n < 0) {
                                                detectVerticalDragGestures(
                                                    onDragStart = { finger = (spots[item.id]?.topLeft ?: Offset.Zero) + it; pos = finger; angle = 0f; drag = item.id; buzz(1) },
                                                    onDragEnd = { release() }, onDragCancel = { drag = null; hot = null }
                                                ) { pointer, _ -> finger += pointer.positionChange(); pointer.consume() }
                                                return@pointerInput
                                            }
                                            detectDragGestures(
                                                onDragStart = {
                                                    finger = (spots[item.id]?.topLeft ?: Offset.Zero) + it
                                                    pos = finger
                                                    angle = 0f
                                                    drag = item.id
                                                    buzz(1)
                                                },
                                                onDragEnd = { release() },
                                                onDragCancel = { drag = null; hot = null }
                                            ) { change, amount -> change.consume(); finger += amount }
                                        }
                                        .combinedClickable(remember { MutableInteractionSource() }, null,
                                            onLongClick = { if (drag == null) { buzz(1); view(item) } },
                                            onClick = {
                                                buzz(0)
                                                val set = picked
                                                if (set != null) picked = if (item.id in set) set - item.id else set + item.id
                                                else sel = if (sel == item.id) null else item.id
                                            }),
                                        mark = item.note.isNotEmpty())
                                }
                            }
                        }
                        Box(Modifier.matchParentSize()) {
                            Tag(t, Modifier.width(48.dp).fillMaxHeight().then(if (n >= 0) Modifier.tap { sel?.let { move(it, n) } ?: rename(n) } else Modifier))
                        }
                    }
                }
            }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot(); height = it.size.height }) {
        Column(Modifier.fillMaxSize().then(if (search) Modifier.blur(20.dp) else Modifier).drawWithContent {
            content.record { this@drawWithContent.drawContent() }
            drawLayer(content)
        }.statusBarsPadding().verticalScroll(scroll).padding(12.dp, 24.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Pill(Modifier.size(48.dp), onClick = back) { BackIcon() }
                Pill(Modifier.size(48.dp), onClick = {
                    ask {
                        @Composable fun Action(label: String, run: () -> Unit) = Pill(Modifier.fillMaxWidth(), onClick = { close(); run() }) { Txt(label, 15, 800) }
                        Sheet(b.name, close, cancel = false, ok = tr("Close", "Закрыть")) {
                            Action(tr("Share picture", "Поделиться картинкой"), share)
                            Action(tr("Tiers", "Тиры"), edit)
                            Action(tr("Duel", "Дуэль"), duel)
                            Action(tr("Select several", "Выбрать несколько")) { sel = null; picked = emptySet() }
                            Action(tr("Presentation", "Презентация")) { show = true }
                            Action(tr("Sort by rating", "Сортировать по оценке")) { moves++; change(latest.copy(items = latest.items.sortedByDescending { it.rating })) }
                        }
                    }
                }) { DotsIcon() }
            }
            Txt(b.name, 38, 800, modifier = Modifier.padding(6.dp, 12.dp, 6.dp, 0.dp))
            Txt(meta(b), 12, color = LocalSkin.current.mut, modifier = Modifier.padding(horizontal = 6.dp))
            b.tiers.indices.forEach { tierRow(it) }
            if (loose) Spacer(Modifier.height(130.dp))
            Spacer(Modifier.height(130.dp))
        }
        if (loose && !search) {
            var tall by remember { mutableStateOf(0) }
            // It slides away while a picture is carried, so the lower tiers stay free.
            val away by animateFloatAsState(if (drag != null) 1f else 0f, spring(.85f, 220f), label = "tray")
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp, 0.dp, 12.dp, 98.dp)
                .graphicsLayer { translationY = away * (tall - 44.dp.toPx()).coerceAtLeast(0f) }.onSizeChanged { tall = it.height }
                .glow(LocalSkin.current.shadow, 30.dp).then(frostedUnder(content, origin, 30.dp)).border(1.dp, LocalSkin.current.rim, RoundedCornerShape(30.dp)).animateContentSize(spring(.85f, 220f)).padding(6.dp)) {
                Row(Modifier.fillMaxWidth().pointerInput(Unit) { detectVerticalDragGestures { c, dy -> c.consume(); if (dy < -2) open = true else if (dy > 2) open = false } }
                    .tap { open = !open }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt((if (open) "▼  " else "▲  ") + tr("Unranked", "Без тира") + " · " + b.items.count { it.tier < 0 }, 13, 800, modifier = Modifier.weight(1f))
                    if (b.items.any { it.tier < 0 }) Txt(tr("Duel ›", "Дуэль ›"), 13, 800, Accent, Modifier.tap(duel))
                }
                if (open) tierRow(-1)
            }
        }
        picked?.let { set ->
            BackHandler { picked = null }
            fun apply(items: List<Item>) { moves++; buzz(2); picked = null; change(latest.copy(items = items)) }
            Bar(frosted) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                    latest.tiers.forEachIndexed { n, t ->
                        Pill(Modifier.size(48.dp), onClick = { apply(latest.items.map { if (it.id in set) it.copy(tier = n) else it }) }) { Txt(t.name, 16, 800, Color(t.color)) }
                    }
                }
                Pill(Modifier.size(48.dp), onClick = { apply(latest.items.filter { it.id !in set }) }) { Icon("M4 7h16M9 7V4h6v3M7 7l1 13h8l1-13", 2f, Color(0xFFFF6B5A)) }
                Pill(Modifier.size(48.dp), onClick = { picked = null }) { Txt("✕", 18) }
            }
        }
        if (!search && picked == null) Bar(frosted) {
            if (sel != null) Pill(onClick = {
                val doomed = latest.items.find { it.id == sel }
                if (doomed != null) {
                    crumble(spots[doomed.id], cache[doomed.path], listOf(Accent), 6, 8)
                    buzz(2)
                    sel = null
                    moves++
                    change(latest.copy(items = latest.items - doomed))
                }
            }) {
                Txt(if (sel != null) tr("Remove", "Удалить") else "", modifier = Modifier.padding(horizontal = 22.dp))
            }
            Pill(Modifier.weight(1f), main = true, onClick = {
                ask {
                    Sheet(tr("Add pictures", "Добавить картинки"), close, ok = tr("From gallery", "Из галереи"),
                        onOk = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Pill(Modifier.fillMaxWidth(), onClick = { close(); search = true }) { Txt(tr("Search the web", "Поиск в интернете"), 16, 800) }
                    }
                }
            }) {
                Txt(tr("+ Add items", "+ Добавить"), 16, 800, OnAccent)
            }
        }
        if (search) WebSearch({ search = false }) { change(latest.copy(items = latest.items + unseen(latest.items, listOf(it)))) }
        if (show) Present(b) { show = false }
        b.items.find { it.id == drag }?.let {
            Thumb(it.path, 52, 68, Modifier
                .offset { IntOffset((pos.x - origin.x - 26 * dp).roundToInt(), (pos.y - origin.y - 14 * dp).roundToInt()) }
                .graphicsLayer { rotationZ = angle; scaleX = 1.18f; scaleY = 1.18f; transformOrigin = TransformOrigin(.5f, 0f) }
                .glow(Color(0x99000000), 12.dp), 12)
        }
    }
}

@Composable
fun TierEditor(b: Board, close: () -> Unit, done: (Board, List<Int>) -> Unit) {
    var list by remember { mutableStateOf(b.tiers.mapIndexed { n, t -> n to t }) }
    var next by remember { mutableStateOf(-2) }
    var picking by remember { mutableStateOf<Int?>(null) }
    var dragged by remember { mutableStateOf<Int?>(null) }
    var shift by remember { mutableStateOf(0f) }
    val heights = remember { mutableMapOf<Int, Int>() }
    val gap = with(LocalDensity.current) { 8.dp.toPx() }
    fun pull(old: Int, dy: Float) {
        shift += dy
        val at = list.indexOfFirst { it.first == old }
        val to = if (shift > 0) at + 1 else at - 1
        if (at < 0 || to !in list.indices) return
        val step = (heights[list[to].first] ?: return) + gap
        if (kotlin.math.abs(shift) > step / 2) {
            list = list.toMutableList().also { java.util.Collections.swap(it, at, to) }
            shift -= if (shift > 0) step else -step
            buzz(0)
        }
    }
    fun set(old: Int, t: Tier) { list = list.map { if (it.first == old) old to t else it } }
    BottomSheet(tr("Edit tiers", "Тиры"), close, onOk = {
        val ids = list.map { it.first }
        done(b.copy(tiers = list.map { it.second.copy(name = it.second.name.ifBlank { "?" }) },
            items = b.items.map { i -> i.copy(tier = if (i.tier < 0) -1 else ids.indexOf(i.tier)) }),
            b.tiers.indices.filter { it !in ids })
    }) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            list.forEach { (old, t) ->
                key(old) {
                    Column(Modifier.fillMaxWidth().zIndex(if (dragged == old) 1f else 0f)
                        .graphicsLayer { translationY = if (dragged == old) shift else 0f }
                        .onSizeChanged { heights[old] = it.height }.glass(22).animateContentSize(spring(.85f, 220f)).padding(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(32.dp, 44.dp).pointerInput(old) {
                                detectDragGestures(onDragStart = { dragged = old; shift = 0f; picking = null; buzz(1) },
                                    onDragEnd = { dragged = null }, onDragCancel = { dragged = null }) { change, d -> change.consume(); pull(old, d.y) }
                            }, Alignment.Center) { Icon("M5 8h14M5 12h14M5 16h14", 2f, LocalSkin.current.mut, 22) }
                            Box(Modifier.size(44.dp).press { picking = if (picking == old) null else old }.clip(CircleShape).background(Color(t.color)))
                            Input(t.name, { set(old, t.copy(name = it.take(4))) }, tr("Name", "Название"), Modifier.weight(1f).padding(horizontal = 4.dp), false)
                            Box(Modifier.size(44.dp).press { if (list.size > 1) list = list.filter { it.first != old } }, Alignment.Center) {
                                Icon("M4 7h16M9 7V4h6v3M7 7l1 13h8l1-13", 2f, LocalSkin.current.mut, 20)
                            }
                        }
                        if (picking == old) ColorPicker(t.color) { c -> set(old, list.first { it.first == old }.second.copy(color = c)) }
                    }
                }
            }
        }
        if (list.size < 10) Pill(Modifier.fillMaxWidth(), onClick = { list = list + (next to Tier("", BASE[list.size % 5])); next-- }) {
            Txt(tr("+ Add tier", "+ Добавить тир"), color = Accent)
        }
    }
}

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

fun picture(c: android.content.Context, b: Board, style: Int, wide: Boolean, quality: Float, labels: Boolean, top: Int) =
    if (top == 1) drawTop(c, b, style == 1, labels, wide, tr("Top 5 · ", "Топ-5 · ") + b.name)
    else if (top == 2) drawYear(c, b.copy(items = b.items.filter { it.done > 0 && SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(it.done)) ==
        SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(b.date)) }.ifEmpty { b.items }), style == 1, labels, tr("My year ", "Итоги года ") + SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(b.date)),
        plural(b.items.size, "item", "картинка", "картинки", "картинок"))
    else drawBoard(c, b, style, meta(b, false), wide, quality, labels)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
        setContent { App() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    @Suppress("DEPRECATION")
    private fun receive(intent: Intent) {
        if (intent.type?.startsWith("image/") == true) {
            val many = intent.clipData
            shared = if (many != null) List(many.itemCount) { many.getItemAt(it).uri }.filter { it?.scheme == "content" } else emptyList()
            return
        }
        val uri = if (intent.action == Intent.ACTION_SEND) intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM) else intent.data
        if (uri?.scheme == "content") incoming = uri
    }
}

@Composable
fun App() {
    val c = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefs = remember { c.getSharedPreferences("s", 0) }
    var theme by remember { mutableStateOf(prefs.getString("theme", "auto")!!) }
    var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    var low by remember { mutableStateOf(prefs.getBoolean("low", false)) }
    var guard by remember { mutableStateOf(prefs.getBoolean("guard", false)) }
    remember { ru = prefs.getBoolean("ru", Locale.getDefault().language == "ru"); true }
    fun put(k: String, v: Boolean) = prefs.edit().putBoolean(k, v).apply()
    val vibrator = remember { c.getSystemService(Vibrator::class.java) }
    buzz = { kind ->
        if (haptics) vibrator.vibrate(VibrationEffect.createPredefined(
            intArrayOf(VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_HEAVY_CLICK)[kind]))
    }
    val dark = if (theme == "auto") isSystemInDarkTheme() else theme == "dark"
    val skin = remember(dark) { Skin(dark) }
    SideEffect {
        val bars = WindowCompat.getInsetsController((view.context as Activity).window, view)
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
    }

    var boards by remember { mutableStateOf(load(c)) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var tiermaker by remember { mutableStateOf<String?>(null) }
    val links = LocalUriHandler.current
    var query by rememberSaveable { mutableStateOf("") }
    var splash by rememberSaveable { mutableStateOf(true) }
    var originY by remember { mutableStateOf(.5f) }
    var dialog by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    var undo by remember { mutableStateOf<List<Board>?>(null) }
    var duel by rememberSaveable { mutableStateOf<String?>(null) }
    fun size(l: List<Board>) = l.size + l.sumOf { it.items.size + it.tiers.size }
    fun commit(l: List<Board>) {
        undo = if (size(l) < size(boards)) boards else null
        val gone = removed(boards, l)
        if (gone.isNotEmpty()) saveTrash(c, gone + loadTrash(c))
        boards = l
        save(c, l)
    }
    LaunchedEffect(undo) { if (undo != null) { delay(3000); undo = null } }
    LaunchedEffect(Unit) {
        val used = (boards + loadTrash(c)).flatMap { it.items }.map { it.path }.toSet()
        // Only when the boards were really read, so a failed load never removes pictures.
        if (used.isNotEmpty()) withContext(Dispatchers.IO) {
            c.filesDir.listFiles()?.filter { it.name.endsWith(".img") && it.path !in used }?.forEach { it.delete() }
        }
    }
    fun change(b: Board) = commit(boards.map { if (it.id == b.id) b else it })
    fun close() { dialog = null }
    fun info(title: String, text: String) { dialog = { Sheet(title, ::close, cancel = false) { Txt(text) } } }
    BackHandler(settings || openId != null) { if (duel != null) duel = null else if (settings) settings = false else openId = null }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { backup(c, uri, boards) }
            if (!ok) info(tr("File not saved", "Файл не сохранён"), tr("The backup could not be written.", "Не удалось записать копию."))
        }
    }
    var auto by remember { mutableStateOf(prefs.getBoolean("auto", true)) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            prefs.edit().putString("folder", uri.toString()).putLong("autoAt", 0).apply()
            auto = true
            put("auto", true)
            Toast.makeText(c, tr("Folder chosen", "Папка выбрана"), Toast.LENGTH_SHORT).show()
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) incoming = uri }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val restored = withContext(Dispatchers.IO) { restore(c, uri) }
            if (restored == null) info(tr("Restore failed", "Не удалось восстановить"), tr("This is not a Tierly backup.", "Это не резервная копия Tierly."))
            else {
                dialog = {
                    Sheet(tr("Replace all boards?", "Заменить все доски?"), ::close, onOk = { commit(restored) }) {
                        Txt(tr("Current boards will be overwritten by the backup.", "Текущие доски заменятся копией."))
                    }
                }
            }
        }
    }

    LaunchedEffect(auto) {
        val now = System.currentTimeMillis()
        if (auto && boards.isNotEmpty() && now - prefs.getLong("autoAt", 0) > 3 * 86_400_000L) {
            val made = withContext(Dispatchers.IO) { prefs.getString("folder", null)?.let { saveToFolder(c, android.net.Uri.parse(it), "tierly-auto-$now.tierly", boards) }
                    ?: saveToDownloads(c, "tierly-auto-$now.tierly", boards) }
            if (made != null) {
                // Remove the previous copy only after the new one is written.
                prefs.getString("autoUri", null)?.let { old ->
                    val gone = android.net.Uri.parse(old)
                    runCatching { android.provider.DocumentsContract.deleteDocument(c.contentResolver, gone) }.onFailure { runCatching { c.contentResolver.delete(gone, null, null) } }
                }
                prefs.edit().putLong("autoAt", now).putString("autoUri", made.toString()).apply()
            }
        }
    }
    LaunchedEffect(incoming) {
        val uri = incoming ?: return@LaunchedEffect
        val found = withContext(Dispatchers.IO) { restore(c, uri) }
        incoming = null
        if (found.isNullOrEmpty()) info(tr("Could not open", "Не удалось открыть"), tr("This is not a TIERLY board.", "Это не доска TIERLY."))
        else dialog = {
            Sheet(tr("Add this board?", "Добавить доску?"), ::close, ok = tr("Add", "Добавить"), onOk = {
                commit(boards + found.map { it.copy(id = uid()) })
            }) { Txt(found.joinToString("\n") { it.name + " · " + it.items.size }) }
        }
    }
    fun shareBoard(b: Board) {
        scope.launch {
            val safe = b.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "board" }
            val uri = withContext(Dispatchers.IO) { saveToDownloads(c, "$safe.tierly", listOf(b)) }
            if (uri == null) info(tr("File not saved", "Файл не сохранён"), tr("Could not create the file.", "Не удалось создать файл."))
            else {
                val intent = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                intent.clipData = ClipData.newRawUri("", uri)
                c.startActivity(Intent.createChooser(intent, null))
            }
        }
    }

    fun trash() {
        dialog = {
            var list by remember { mutableStateOf(loadTrash(c)) }
            Sheet(tr("Trash · 30 days", "Корзина · 30 дней"), ::close, cancel = false) {
                if (list.isEmpty()) Txt(tr("Empty", "Пусто"), color = LocalSkin.current.mut)
                list.take(30).forEach { entry ->
                    Pill(Modifier.fillMaxWidth(), onClick = {
                        val there = boards.find { it.id == entry.id }
                        commit(if (there == null) boards + entry else boards.map { b ->
                            if (b.id != entry.id) b else b.copy(items = b.items + entry.items.filter { i -> b.items.none { it.id == i.id } }
                                .map { if (it.tier < b.tiers.size) it else it.copy(tier = -1) })
                        })
                        list = list - entry
                        saveTrash(c, list)
                    }) { Txt(tr("Restore: ", "Вернуть: ") + entry.name + " · " + entry.items.size, 13, modifier = Modifier.padding(8.dp)) }
                }
                if (list.isNotEmpty()) Pill(Modifier.fillMaxWidth(), onClick = { list = emptyList(); saveTrash(c, list) }) { Txt(tr("Empty the trash", "Очистить корзину"), 14, 800, Color(0xFFFF6B5A)) }
            }
        }
    }
    LaunchedEffect(shared) {
        val uris = shared.ifEmpty { return@LaunchedEffect }
        shared = emptyList()
        if (boards.isEmpty()) info(tr("No boards", "Нет досок"), tr("Create a board first, then share again.", "Сначала создайте доску, потом поделитесь снова."))
        else dialog = {
            Sheet(tr("Add to which board?", "В какую доску?"), ::close, cancel = false, ok = tr("Cancel", "Отмена")) {
                boards.forEach { b ->
                    Pill(Modifier.fillMaxWidth(), onClick = {
                        close()
                        scope.launch {
                            val added = withContext(Dispatchers.IO) { unseen(b.items, uris.mapNotNull { importImage(c, it) }) }
                            boards.find { it.id == b.id }?.let { change(it.copy(items = it.items + added)) }
                            openId = b.id
                        }
                    }) { Txt(b.name, 15, 800) }
                }
            }
        }
    }

    fun newBoard() {
        dialog = {
            var name by remember { mutableStateOf("") }
            Sheet(tr("New board", "Новая доска"), ::close, onOk = {
                if (name.isNotBlank()) {
                    val b = Board(uid(), name.trim(), listOf("S", "A", "B", "C", "D").mapIndexed { n, s -> Tier(s, BASE[n]) })
                    commit(boards + b)
                    openId = b.id
                }
            }) { Input(name, { name = it.take(60) }, tr("Board name", "Название доски")) }
        }
    }
    fun menu(b: Board) {
        dialog = {
            var name by remember { mutableStateOf(b.name) }
            var sure by remember { mutableStateOf(false) }
            Sheet(b.name, ::close, onOk = { change(b.copy(name = name.ifBlank { b.name })) }) {
                Input(name, { name = it.take(60) }, tr("Board name", "Название доски"))
                Pill(Modifier.fillMaxWidth(), onClick = { change(b.copy(pinned = !b.pinned)); close() }) {
                    Txt(if (b.pinned) tr("Unpin", "Открепить") else tr("Pin to top", "Закрепить"), 16, 800)
                }
                Pill(Modifier.fillMaxWidth(), onClick = {
                    commit(boards + b.copy(id = uid(), name = b.name + tr(" (copy)", " (копия)"), pinned = false, items = b.items.map { it.copy(id = uid()) }))
                    close()
                }) { Txt(tr("Duplicate", "Сделать копию"), 16, 800) }
                Pill(Modifier.fillMaxWidth(), onClick = { close(); shareBoard(b) }) { Txt(tr("Share board", "Поделиться доской"), 16, 800) }
                Pill(Modifier.fillMaxWidth(), onClick = {
                    if (!sure) { sure = true } else {
                        crumble(cardRects[b.id], null, b.tiers.map { Color(it.color) }, 14, 8)
                        commit(boards.filter { it.id != b.id })
                        close()
                    }
                }) { Txt(if (sure) tr("Tap again to delete", "Нажмите ещё раз") else tr("Delete board", "Удалить доску"), 16, 800, Color(0xFFFF6B5A)) }
            }
        }
    }
    fun send(b: Board, style: Int, wide: Boolean, jpeg: Boolean, labels: Boolean, top: Int) {
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching { savePicture(c, picture(c, b, style, wide, if (low) .7f else 1f, labels, top), jpeg) }.getOrNull()
            }
            if (uri == null) info(tr("Image not saved", "Картинка не сохранена"), tr("Could not create the image.", "Не удалось создать картинку."))
            else {
                Toast.makeText(c, tr("Saved to gallery", "Сохранено в галерею"), Toast.LENGTH_SHORT).show()
                val intent = Intent(Intent.ACTION_SEND).setType(if (jpeg) "image/jpeg" else "image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                intent.clipData = ClipData.newRawUri("", uri)
                c.startActivity(Intent.createChooser(intent, null))
            }
        }
    }
    fun share(b: Board) {
        dialog = {
            var style by remember { mutableStateOf(if (dark) 1 else 0) }
            var wide by remember { mutableStateOf(false) }
            var jpeg by remember { mutableStateOf(false) }
            var labels by remember { mutableStateOf(true) }
            var top by remember { mutableStateOf(0) }
            var more by remember { mutableStateOf(false) }
            val preview by produceState<ImageBitmap?>(null, style, wide, labels, top) {
                value = withContext(Dispatchers.IO) { runCatching { picture(c, b, style, wide, .5f, labels, top).asImageBitmap() }.getOrNull() }
            }
            Sheet(tr("Export", "Экспорт"), ::close, ok = tr("Save and share", "Сохранить и отправить"), onOk = { send(b, style, wide, jpeg, labels, top) }) {
                Box(Modifier.fillMaxWidth().height(180.dp).animateContentSize(), Alignment.Center) {
                    preview?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
                Choice(listOf(tr("Light", "Светлая"), tr("Dark", "Тёмная")), style) { style = it }
                Choice(listOf(tr("Vertical", "Вертикально"), tr("Horizontal", "Горизонтально")), if (wide) 1 else 0) { wide = it == 1 }
                Pill(Modifier.fillMaxWidth(), onClick = { more = !more }) { Txt((if (more) "▲  " else "▼  ") + tr("More options", "Дополнительно")) }
                if (more) {
                    Choice(listOf(tr("No text", "Без подписей"), tr("With text", "С подписями")), if (labels) 1 else 0) { labels = it == 1 }
                    Choice(listOf("PNG", "JPEG"), if (jpeg) 1 else 0) { jpeg = it == 1 }
                    Choice(listOf(tr("Whole list", "Весь список"), tr("Top 5", "Топ-5"), tr("My year", "Итоги")), top) { top = it }
                }
            }
        }
    }

    CompositionLocalProvider(LocalSkin provides skin) {
        BoxWithConstraints(Modifier.fillMaxSize().background(skin.bg)) {
            val max = ((minOf(maxWidth.value, 640f) - 120) / 34).toInt().coerceIn(3, 7)
            val soft = if (dialog != null || loading) 16.dp else 0.dp
            Box(Modifier.fillMaxSize().then(if (soft > 0.dp) Modifier.blur(soft) else Modifier)) {
            Haze()
            AnimatedContent(if (settings) "settings" else if (duel != null) "duel" else openId ?: "home", transitionSpec = {
                (fadeIn(tween(520, easing = Ease)) + scaleIn(spring(.9f, 170f), .92f, TransformOrigin(.5f, originY))) togetherWith fadeOut(tween(160))
            }, label = "screen") { screen ->
                val open = boards.find { it.id == screen }
                Box(Modifier.fillMaxSize()) {
                    if (screen == "settings") Page {
                        Pill(Modifier.size(48.dp), onClick = { settings = false }) { BackIcon() }
                        Txt(tr("Settings", "Настройки"), 38, 800, modifier = Modifier.padding(6.dp, 12.dp))
                        Group(tr("Appearance", "Оформление")) {
                            Line(tr("Theme", "Тема"), when (theme) { "dark" -> tr("dark", "Тёмная"); "light" -> tr("light", "Светлая"); else -> tr("auto", "Как в системе") }) {
                                theme = when (theme) { "auto" -> "dark"; "dark" -> "light"; else -> "auto" }
                                prefs.edit().putString("theme", theme).apply()
                            }
                            Line(tr("Language", "Язык"), tr("English", "Русский")) { ru = !ru; put("ru", ru) }
                            Line(tr("Haptics", "Вибрация"), toggle = haptics) { haptics = !haptics; put("haptics", haptics) }
                            Line(tr("Touch protection", "Защита от касаний"), toggle = guard) { guard = !guard; put("guard", guard) }
                        }
                        Group(tr("Data", "Данные")) {
                            Line(tr("Auto copy", "Автокопия"), toggle = auto, onSwitch = { auto = !auto; put("auto", auto) }) { folder.launch(null) }
                            Line(tr("Trash", "Корзина")) { trash() }
                            Line(tr("Back up boards", "Резервная копия")) { saver.launch("tierly-backup.json") }
                            Line(tr("Restore backup", "Восстановить копию")) { opener.launch(arrayOf("*/*")) }
                            Line(tr("Export quality", "Качество экспорта"), if (low) tr("Standard", "Обычное") else tr("High", "Высокое")) { low = !low; put("low", low) }
                        }
                        Group(tr("About", "О приложении")) {
                            Line(tr("Send feedback", "Отправить отзыв")) { runCatching { links.openUri("https://t.me/deadweight225") } }
                            Line(tr("Privacy policy", "Конфиденциальность")) {
                                info(tr("Privacy policy", "Конфиденциальность"), tr("Your boards and pictures are stored only on this device. Tierly does not send them anywhere. Web search opens Bing, which receives your search words.",
                                    "Доски и картинки хранятся только на этом устройстве. Tierly никуда их не отправляет. Поиск картинок использует Bing, и он получает ваш запрос."))
                            }
                        }
                    } else if (screen == "duel") boards.find { it.id == duel }?.let { Duel(it, ::change) { duel = null } }
                    else if (open != null) BoardScreen(open, false, { openId = null }, ::change, { share(open) },
                        rename = { n ->
                            dialog = {
                                var name by remember { mutableStateOf(open.tiers[n].name) }
                                var color by remember { mutableStateOf(open.tiers[n].color) }
                                Sheet(tr("Tier", "Тир"), ::close, onOk = {
                                    change(open.copy(tiers = open.tiers.mapIndexed { k, t -> if (k == n) Tier(name.ifBlank { t.name }, color) else t }))
                                }) {
                                    Input(name, { name = it.take(4) }, tr("Name", "Название"))
                                    ColorPicker(color) { color = it }
                                    if (open.tiers.size > 1) Pill(Modifier.fillMaxWidth(), onClick = {
                                        crumble(tierRects[n], null, listOf(Color(open.tiers[n].color)), 16, 4)
                                        change(open.copy(tiers = open.tiers.filterIndexed { k, _ -> k != n },
                                            items = open.items.map { i -> i.copy(tier = if (i.tier == n) -1 else if (i.tier > n) i.tier - 1 else i.tier) }))
                                        close()
                                    }) { Txt(tr("Delete tier", "Удалить тир"), 16, 800, Color(0xFFFF6B5A)) }
                                }
                            }
                        },
                        edit = {
                            dialog = {
                                TierEditor(open, ::close) { next, removed ->
                                    removed.forEach { n -> crumble(tierRects[n], null, listOf(Color(open.tiers[n].color)), 16, 4) }
                                    change(next)
                                }
                            }
                        },
                        skipped = { info(tr("Some pictures were skipped", "Часть картинок пропущена"), tr("Some files could not be read.", "Некоторые файлы не удалось прочитать.")) },
                        guard = guard, ask = { dialog = it }, close = ::close, duel = { duel = open.id }, view = { item ->
                            fun update(f: (List<Item>) -> List<Item>) { boards.find { it.id == open.id }?.let { change(it.copy(items = f(it.items))) } }
                            dialog = {
                                PictureSheet(item, ::close, { made -> update { list -> list.map { if (it.id == made.id) made.copy(tier = it.tier) else it } } }) {
                                    update { list -> list.filter { it.id != item.id } }
                                }
                            }
                        })
                    else {
                        val behind = rememberGraphicsLayer()
                        var start by remember { mutableStateOf(Offset.Zero) }
                        Page(Modifier.onGloballyPositioned { start = it.positionInRoot() }.drawWithContent {
                            behind.record { this@drawWithContent.drawContent() }
                            drawLayer(behind)
                        }) {
                            Row(Modifier.padding(8.dp, 36.dp, 8.dp, 0.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Logo(); Title() }
                            Txt(tr("Your boards", "Ваши доски") + " · ${boards.size}", 13, color = skin.mut, modifier = Modifier.padding(8.dp, 0.dp, 8.dp, 8.dp))
                            if (boards.isEmpty()) Txt(tr("No boards yet. Create your first one.", "Досок пока нет. Создайте первую."), modifier = Modifier.padding(8.dp))
                            if (boards.size > 1) Input(query, { query = it }, tr("Search boards and pictures", "Поиск по доскам и картинкам"))
                            boards.filter { b -> b.name.contains(query, true) || (query.isNotBlank() && b.items.any { it.name.contains(query, true) }) }
                                .sortedByDescending { it.pinned }.forEachIndexed { i, b ->
                                key(b.id) {
                                    if (b.pinned) Txt(tr("PINNED", "ЗАКРЕПЛЕНО"), 12, 800, Accent, Modifier.padding(start = 12.dp))
                                    BoardCard(b, i, max, { change(b.copy(closed = !b.closed)) }, { y ->
                                        originY = (y / view.height).coerceIn(0f, 1f)
                                        openId = b.id
                                    }, { menu(b) })
                                }
                            }
                            Spacer(Modifier.height(130.dp))
                        }
                        Bar(frostedUnder(behind, start)) {
                            Pill(Modifier.size(48.dp), onClick = { originY = .95f; settings = true }) { GearIcon() }
                            Pill(Modifier.size(48.dp), onClick = {
                                dialog = {
                                    Sheet(tr("Import", "Импорт"), ::close, ok = tr("Board from file", "Доска из файла"), onOk = { importer.launch(arrayOf("*/*")) }) {
                                        Pill(Modifier.fillMaxWidth(), onClick = {
                                            dialog = {
                                                var link by remember { mutableStateOf("") }
                                                Sheet("TierMaker", ::close, ok = tr("Import by link", "Импорт по ссылке"), onOk = {
                                                    if (link.isNotBlank()) tiermaker = link.trim()
                                                }) {
                                                    Input(link, { link = it }, "tiermaker.com/create/…")
                                                    Pill(Modifier.fillMaxWidth(), onClick = { close(); tiermaker = "" }) { Txt(tr("Open the site", "Открыть сайт"), 16, 800) }
                                                }
                                            }
                                        }) { Txt("TierMaker", 16, 800) }
                                    }
                                }
                            }) { Icon("M12 4v11M7 10l5 5 5-5M5 20h14") }
                            Pill(Modifier.weight(1f), main = true, onClick = ::newBoard) { Txt(tr("+ New board", "+ Новая доска"), 16, 800, OnAccent) }
                        }
                    }
                }
            }
            }
            tiermaker?.let { link -> TierMaker(link, { tiermaker = null }) { board -> commit(boards + board); tiermaker = null; openId = board.id } }
            Debris()
            AnimatedVisibility(undo != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 80.dp),
                enter = fadeIn(tween(400)) + scaleIn(spring(.7f, 250f), .8f), exit = fadeOut(tween(400))) {
                Pill(main = true, onClick = { undo?.let { commit(it) }; undo = null }) { Txt(tr("↶ Undo", "↶ Вернуть"), 15, 800, OnAccent, Modifier.padding(horizontal = 22.dp)) }
            }
            dialog?.invoke()
            if (splash) Splash { splash = false }
        }
    }
}
