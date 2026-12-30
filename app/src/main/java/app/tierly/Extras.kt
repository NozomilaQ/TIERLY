package app.tierly

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import kotlin.math.*
import kotlin.random.Random

// ---------- crumbling ----------
class Piece(val src: IntOffset, val srcSize: IntSize, val at: Offset, val size: Size, val color: Color,
    val speed: Offset, val spin: Float)
class Burst(val image: ImageBitmap?, val pieces: List<Piece>)
val bursts = mutableStateListOf<Burst>()

fun crumble(area: Rect?, image: ImageBitmap?, colors: List<Color>, columns: Int, rows: Int) {
    if (area == null || area.isEmpty) return
    val w = area.width / columns
    val h = area.height / rows
    // Same centre crop as the thumbnail.
    val k = if (image == null) 1f else max(area.width / image.width, area.height / image.height)
    val left = if (image == null) 0f else (image.width - area.width / k) / 2
    val top = if (image == null) 0f else (image.height - area.height / k) / 2
    val pieces = List(columns * rows) { n ->
        val x = n % columns
        val y = n / columns
        Piece(IntOffset((left + x * w / k).toInt(), (top + y * h / k).toInt()), IntSize(max(1, (w / k).toInt()), max(1, (h / k).toInt())),
            Offset(area.left + x * w, area.top + y * h), Size(w, h), colors.random(),
            Offset((Random.nextFloat() - .5f) * 420f, Random.nextFloat() * -500f + y * 40f), (Random.nextFloat() - .5f) * 500f)
    }
    bursts.add(Burst(image, pieces))
}

@Composable
fun Debris() {
    bursts.forEach { burst ->
        key(burst) {
            val t = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                t.animateTo(1.1f, tween(1100, easing = LinearEasing))
                bursts.remove(burst)
            }
            Canvas(Modifier.fillMaxSize()) {
                val s = t.value
                val alpha = (1f - (s / 1.1f) * (s / 1.1f)).coerceIn(0f, 1f)
                burst.pieces.forEach { p ->
                    val pos = p.at + p.speed * s + Offset(0f, 2600f * s * s / 2)
                    rotate(p.spin * s, pos + Offset(p.size.width / 2, p.size.height / 2)) {
                        if (burst.image != null) drawImage(burst.image, p.src, p.srcSize, IntOffset(pos.x.toInt(), pos.y.toInt()),
                            IntSize(p.size.width.toInt() + 1, p.size.height.toInt() + 1), alpha)
                        else drawRect(p.color, pos, p.size * .92f, alpha)
                    }
                }
            }
        }
    }
}

// ---------- colour wheel ----------
@Composable
fun ColorPicker(color: Long, set: (Long) -> Unit) {
    var tab by remember { mutableStateOf(if (color in PAL) 0 else 1) }
    var chosen by remember { mutableStateOf(color) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
        Choice(listOf(tr("Ready colors", "Готовые"), tr("Palette", "Палитра")), tab) { tab = it }
        if (tab == 0) PAL.chunked(6).forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                line.forEach { p ->
                    Box(Modifier.size(34.dp).press { chosen = p; set(p) }.clip(CircleShape).background(Color(p))
                        .border(if (chosen == p) 3.dp else 0.dp, if (chosen == p) LocalSkin.current.fg else Color.Transparent, CircleShape))
                }
            }
        } else Wheel(chosen) { chosen = it; set(it) }
    }
}

@Composable
private fun Wheel(color: Long, set: (Long) -> Unit) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(color.toInt(), it) } }
    var h by remember { mutableStateOf(start[0]) }
    var s by remember { mutableStateOf(start[1]) }
    var v by remember { mutableStateOf(start[2]) }
    val latest by rememberUpdatedState(set)
    fun emit() = latest(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFF)
    fun wheel(p: Offset, size: IntSize) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val d = p - c
        h = (Math.toDegrees(atan2(d.y, d.x).toDouble()).toFloat() + 360f) % 360f
        s = (d.getDistance() / c.x).coerceIn(0f, 1f)
        emit()
    }
    fun bright(x: Float, width: Int) {
        v = (x / width).coerceIn(.15f, 1f)
        emit()
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Canvas(Modifier.size(180.dp)
            .pointerInput(Unit) { detectTapGestures { wheel(it, size) } }
            .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); wheel(change.position, size) } }) {
            val r = size.width / 2
            drawCircle(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent)))
            drawCircle(Color.Black.copy(alpha = 1f - v))
            val a = Math.toRadians(h.toDouble())
            val dot = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (s * r)
            drawCircle(Color.Black, 11.dp.toPx(), dot)
            drawCircle(Color.White, 9.dp.toPx(), dot)
            drawCircle(Color.hsv(h, s, v), 6.dp.toPx(), dot)
        }
        Canvas(Modifier.fillMaxWidth().height(28.dp)
            .pointerInput(Unit) { detectTapGestures { bright(it.x, size.width) } }
            .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); bright(change.position.x, size.width) } }) {
            drawRoundRect(Brush.horizontalGradient(listOf(Color.Black, Color.hsv(h, s, 1f))), cornerRadius = CornerRadius(size.height / 2))
            drawCircle(Color.White, size.height / 2 - 2, Offset((v * size.width).coerceIn(size.height / 2, size.width - size.height / 2), size.height / 2))
        }
    }
}

// ---------- web search ----------
private const val AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36"

fun bytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray {
    require(url.startsWith("http"))
    val link = URL(url.replaceFirst("http://", "https://")).openConnection()
    link.connectTimeout = 10000
    link.readTimeout = 15000
    link.setRequestProperty("User-Agent", AGENT)
    link.setRequestProperty("Accept-Language", if (ru) "ru-RU,ru;q=0.9,en;q=0.8" else "en-US,en;q=0.9")
    headers.forEach { (k, v) -> link.setRequestProperty(k, v) }
    return link.getInputStream().use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() < 12_000_000)
        }
        out.toByteArray()
    }
}

class Found(val thumb: String, val full: String)

// Bing Images keeps each result's addresses as escaped JSON inside the page.
private fun search(query: String, first: Int, vertical: Boolean): List<Found> {
    val page = String(bytes("https://www.bing.com/images/async?q=" + Uri.encode(query) + "&first=$first&count=60&mmasync=1" + if (vertical) "&qft=+filterui:aspect-tall" else ""))
        .replace("&quot;", "\"").replace("&amp;", "&")
    return Regex("\"murl\":\"(.*?)\".*?\"turl\":\"(.*?)\"").findAll(page)
        .map { Found(it.groupValues[2], it.groupValues[1]) }.distinctBy { it.thumb }.take(60).toList()
}

private fun fetch(c: Context, found: Found, name: String): Item? {
    for (url in listOf(found.full, found.thumb)) {
        val item = runCatching {
            val temp = File(c.cacheDir, "${uid()}.tmp")
            temp.writeBytes(bytes(url))
            val made = importImage(c, Uri.fromFile(temp))
            temp.delete()
            made?.copy(name = name)
        }.getOrNull()
        if (item != null) return item
    }
    return null
}

@Composable
private fun ResultCell(found: Found, added: Boolean, add: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, found.thumb) {
        value = withContext(Dispatchers.IO) {
            runCatching { val b = bytes(found.thumb); android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(.75f).press(add).clip(RoundedCornerShape(16.dp)).background(LocalSkin.current.glass), Alignment.Center) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (added) Box(Modifier.fillMaxSize().background(Color(0x99000000)), Alignment.Center) { Icon("M5 12l5 5 9-10", 3f, Accent, 36) }
    }
}

@Composable
fun WebSearch(close: () -> Unit, add: (Item) -> Unit) {
    BackHandler(onBack = close)
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val latest by rememberUpdatedState(add)
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Found>()) }
    var status by remember { mutableStateOf("") }
    val added = remember { mutableStateListOf<Found>() }
    var busy by remember { mutableStateOf(false) }
    var tall by remember { mutableStateOf(1) }
    val focus = remember { FocusRequester() }
    fun go() {
        val wanted = query.trim()
        if (wanted.isEmpty()) return
        keyboard?.hide()
        status = tr("Searching…", "Ищу…")
        results = emptyList()
        scope.launch {
            val answer = withContext(Dispatchers.IO) { runCatching { search(wanted, 0, tall == 1) } }
            results = answer.getOrDefault(emptyList())
            status = when {
                answer.isFailure -> tr("No connection to the search service", "Нет связи с поиском") + ": " + answer.exceptionOrNull()?.javaClass?.simpleName
                results.isEmpty() -> tr("Nothing found", "Ничего не найдено")
                else -> tr("Choose one or several pictures", "Выберите одну или несколько картинок")
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    Column(Modifier.fillMaxSize().background(LocalSkin.current.solid.copy(alpha = .72f)).pointerInput(Unit) { detectTapGestures { } }
        .statusBarsPadding().navigationBarsPadding().imePadding().padding(8.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(Modifier.size(48.dp), onClick = close) { BackIcon() }
            Input(query, { query = it }, tr("What to find", "Что найти"), Modifier.weight(1f).focusRequester(focus), search = ::go)
            Pill(main = true, onClick = ::go) { Txt(tr("Find", "Найти"), 14, 800, OnAccent, Modifier.padding(horizontal = 14.dp)) }
        }
        Choice(listOf(tr("All", "Все"), tr("Vertical", "Вертикальные")), tall) { tall = it; go() }
        Txt(status, 12, color = LocalSkin.current.mut)
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.thumb }) { found ->
                ResultCell(found, found in added) { if (!busy && !added.remove(found)) added.add(found) }
            }
            if (results.isNotEmpty()) item(span = { GridItemSpan(3) }) {
                Pill(Modifier.fillMaxWidth(), onClick = {
                    val wanted = query.trim()
                    scope.launch {
                        val next = withContext(Dispatchers.IO) { runCatching { search(wanted, results.size + 1, tall == 1) }.getOrDefault(emptyList()) }
                        val known = results.map { it.thumb }.toSet()
                        results = results + next.filter { it.thumb !in known }
                    }
                }) { Txt(tr("Show more", "Показать ещё")) }
            }
        }
        if (added.isNotEmpty()) Pill(Modifier.fillMaxWidth(), main = true, onClick = {
            if (!busy) {
                busy = true
                val name = query.trim()
                scope.launch {
                    var failed = 0
                    for (found in added.toList()) {
                        val item = withContext(Dispatchers.IO) { fetch(c, found, name) }
                        if (item != null) latest(item) else failed++
                    }
                    if (failed > 0) Toast.makeText(c, tr("Not added: ", "Не добавлено: ") + failed, Toast.LENGTH_SHORT).show()
                    close()
                }
            }
        }) { Txt(if (busy) tr("Adding…", "Добавляю…") else tr("Add", "Добавить") + " · ${added.size}", 16, 800, OnAccent) }
    }
}
