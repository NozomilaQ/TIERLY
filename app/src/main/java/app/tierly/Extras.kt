package app.tierly

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
private fun fetch(c: Context, url: String, name: String): Item? = runCatching {
    val bytes = if (url.startsWith("data:")) Base64.decode(url.substringAfter(','), Base64.DEFAULT) else {
        require(url.startsWith("https://"))
        val link = URL(url).openConnection()
        link.connectTimeout = 10000
        link.readTimeout = 15000
        link.getInputStream().use { input ->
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
    val temp = File(c.cacheDir, "${uid()}.tmp")
    temp.writeBytes(bytes)
    val item = importImage(c, Uri.fromFile(temp))
    temp.delete()
    item?.copy(name = name)
}.getOrNull()

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebSearch(close: () -> Unit, add: (Item) -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(add)
    var query by remember { mutableStateOf("") }
    var web by remember { mutableStateOf<WebView?>(null) }
    fun go() {
        web?.loadUrl("https://www.google.com/search?tbm=isch&q=" + Uri.encode(query))
    }
    Column(Modifier.fillMaxSize().background(LocalSkin.current.solid).padding(8.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(Modifier.size(48.dp), onClick = close) { BackIcon() }
            Input(query, { query = it }, tr("What to find", "Что найти"), Modifier.weight(1f))
            Pill(main = true, onClick = ::go) { Txt(tr("Find", "Найти"), 14, 800, OnAccent, Modifier.padding(horizontal = 14.dp)) }
        }
        Txt(tr("Press and hold a picture to add it", "Зажмите картинку, чтобы добавить"), 12, color = LocalSkin.current.mut)
        AndroidView({ context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                webViewClient = WebViewClient()
                setOnLongClickListener {
                    val hit = hitTestResult
                    val url = hit.extra
                    if (url != null && (hit.type == WebView.HitTestResult.IMAGE_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)) {
                        buzz(2)
                        val name = query
                        scope.launch {
                            val item = withContext(Dispatchers.IO) { fetch(c, url, name) }
                            if (item != null) latest(item)
                            Toast.makeText(c, if (item != null) tr("Added", "Добавлено") else tr("Could not add", "Не удалось добавить"), Toast.LENGTH_SHORT).show()
                        }
                        true
                    } else false
                }
                web = this
            }
        }, Modifier.fillMaxWidth().weight(1f), onRelease = { it.destroy() })
    }
}
