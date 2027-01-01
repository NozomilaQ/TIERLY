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
    guard: Boolean, ask: (@Composable () -> Unit) -> Unit, close: () -> Unit, create: (Board) -> Unit) {
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    var filter by remember { mutableStateOf(0) }
    val states = listOf("", "done", "dropped", "wish")
    var show by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(0) }
    val bump = remember { mutableStateMapOf<String, Int>() }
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
            val added = withContext(Dispatchers.IO) { uris.mapNotNull { importImage(c, it, RATIOS[latest.shape]) } }
            val fresh = withContext(Dispatchers.IO) { unseen(latest.items, added) }
            change(latest.copy(items = latest.items + fresh))
            if (fresh.size < added.size) Toast.makeText(c, tr("Duplicates skipped: ", "Повторы пропущены: ") + (added.size - fresh.size), Toast.LENGTH_SHORT).show()
            if (added.size < uris.size) skipped()
        }
    }
    fun rowAt(p: Offset): Int? = if (rows[-1]?.contains(p) == true) -1 else rows.entries.find { it.value.contains(p) }?.key
    fun makeClip(frames: Int, music: android.net.Uri?) {
        android.widget.Toast.makeText(c, tr("Making the video…", "Делаю видео…"), android.widget.Toast.LENGTH_SHORT).show()
        scope.launch {
            val uri = withContext(Dispatchers.IO) { makeVideo(c, latest, frames, music) }
            if (uri == null) android.widget.Toast.makeText(c, tr("Could not make the video", "Не удалось сделать видео"), android.widget.Toast.LENGTH_SHORT).show()
            else {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("video/mp4").putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                c.startActivity(android.content.Intent.createChooser(send, null))
            }
        }
    }
    // Sparks and a sound when a picture reaches the top tier.
    fun cheer(tier: Int, at: Offset) {
        if (tier != 0 || !c.getSharedPreferences("s", 0).getBoolean("fx", true)) return
        sound()
        crumble(Rect(at.x - 40 * dp, at.y - 40 * dp, at.x + 40 * dp, at.y + 40 * dp), null, listOf(Color(0xFFFFC83D), Color(0xFFFFE9A6), Accent), 9, 9)
    }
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
        bump[id] = (bump[id] ?: 0) + 1
        memory[id] = Offset(pos.x - 26 * dp, pos.y - 14 * dp + scroll.value)
        moves++
        val row = rowAt(finger) ?: return
        if (row == -1 && item.tier == -1) return
        if (spots[id]?.inflate(4 * dp)?.contains(finger) == true) return
        val from = latest.items.indexOf(item)
        val rest = latest.items - item
        val before = rest.indexOfFirst { spots[it.id]?.contains(finger) == true }
        if (before < 0 && row == item.tier) return
        cheer(row, finger)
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
                            b.items.filter { it.tier == n && (filter == 0 || it.status == states[filter]) }.forEach { item ->
                                key(item.id, bump[item.id] ?: 0) {
                                    val chosen = if (sel == item.id || picked?.contains(item.id) == true) Modifier.glow(Accent.copy(alpha = .55f), 13.dp, 14.dp, 6.dp).border(3.dp, Accent, RoundedCornerShape(13.dp)) else Modifier
                                    Thumb(item.path, SHAPES[b.shape].first, SHAPES[b.shape].second, Modifier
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
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(Modifier.size(48.dp), onClick = share) { Icon("M12 15V4M8 8l4-4 4 4M5 13v6h14v-6") }
                Pill(Modifier.size(48.dp), onClick = {
                    ask {
                        val actions = listOf(
                            Triple("M12 15V4M8 8l4-4 4 4M5 13v6h14v-6", tr("Share", "Поделиться")) { share() },
                            Triple("M4 6h16M4 12h16M4 18h16", tr("Tiers", "Тиры")) { edit() },
                            Triple("M5 5h5v5H5zM14 5h5v5h-5zM5 14h5v5H5zM14 15l2 2 4-4", tr("Select", "Выбрать")) { sel = null; picked = emptySet() },
                            Triple("M7 8h10a4 4 0 0 1 4 4v3a2 2 0 0 1-4 1l-1-2H8l-1 2a2 2 0 0 1-4-1v-3a4 4 0 0 1 4-4M8 11v2M7 12h2", tr("Games", "Игры")) {
                                ask {
                                    @Composable fun Play(label: String, run: () -> Unit) = Pill(Modifier.fillMaxWidth(), onClick = { close(); run() }) { Txt(label, 15, 800) }
                                    Sheet(tr("Games with the list", "Игры с тир-листом"), close, cancel = false, ok = tr("Close", "Закрыть")) {
                                        Play(tr("Duel", "Дуэль"), duel)
                                        Play(tr("Tournament", "Турнир")) { mode = 1 }
                                        Play(tr("Blind ranking", "Вслепую")) { mode = 2 }
                                        Play(tr("Against a friend", "Вдвоём с другом")) { mode = 3 }
                                        Play(tr("Random pick", "Случайный выбор")) { ask { RandomSheet(latest, close) } }
                                    }
                                }
                            },
                            Triple("M7 5l12 7-12 7z", tr("Show", "Показ")) { show = true },
                            Triple("M5 20V11M12 20V4M19 20v-6", tr("Stats", "Статистика")) { ask { StatsSheet(latest, close) } },
                            Triple("M4 6h11v12H4zM15 10l5-3v10l-5-3", tr("Video", "Видео")) { ask { VideoSheet(close, ::makeClip) } },
                            Triple("M6 4h12v16l-6-4-6 4z", tr("Template", "Шаблон")) { saveTemplate(c, latest); android.widget.Toast.makeText(c, tr("Tiers saved", "Тиры сохранены"), android.widget.Toast.LENGTH_SHORT).show() })
                        Sheet(b.name, close, cancel = false, ok = tr("Close", "Закрыть")) {
                            actions.chunked(3).forEach { line ->
                                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                                    line.forEach { (icon, label, run) ->
                                        Column(Modifier.weight(1f).press { close(); run() }.clip(RoundedCornerShape(22.dp)).background(LocalSkin.current.button).padding(vertical = 14.dp),
                                            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                                            Icon(icon, 2f, Accent, 26)
                                            Txt(label, 11, 700, lines = 1)
                                        }
                                    }
                                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }) { DotsIcon() }
                }
            }
            Txt(b.name, 38, 800, modifier = Modifier.padding(6.dp, 12.dp, 6.dp, 0.dp))
            if (b.desc.isNotEmpty()) Txt(b.desc, 14, modifier = Modifier.padding(horizontal = 6.dp))
            Txt(meta(b), 12, color = LocalSkin.current.mut, modifier = Modifier.padding(horizontal = 6.dp))
            if (b.kind != "other" && (filter != 0 || b.items.any { it.status.isNotEmpty() })) Choice(listOf(tr("All", "Все"),
                if (b.kind == "films") tr("Watched", "Смотрел") else tr("Done", "Прошёл"), tr("Dropped", "Бросил"), tr("Wish", "Хочу")), filter) { filter = it }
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
        if (mode == 1) Tournament(b, { mode = 0 }) { top ->
            scope.launch {
                val uri = withContext(Dispatchers.IO) { runCatching { savePicture(c, drawTop(c, top, true, true, false, b.name), false) }.getOrNull() } ?: return@launch
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png").putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                c.startActivity(android.content.Intent.createChooser(send, null))
            }
        }
        if (mode == 2) Blind(b, { mode = 0 }) { made -> mode = 0; create(made) }
        if (mode == 3) Blind(b, { mode = 0 }, true) { }
        // Shown once, the first time a board is opened.
        var hint by remember { mutableStateOf(c.getSharedPreferences("s", 0).getBoolean("hint", true)) }
        if (hint && b.items.isNotEmpty()) Sheet(tr("How it works", "Как пользоваться"), { hint = false; c.getSharedPreferences("s", 0).edit().putBoolean("hint", false).apply() }, cancel = false) {
            Txt(tr("Drag a picture into a tier.", "Перетащите картинку в тир."), 15)
            Txt(tr("Hold it to see the name and the note.", "Зажмите её: название, заметка, оценка."), 15)
            Txt(tr("Tap a tier letter to change it.", "Нажмите на букву тира, чтобы изменить его."), 15)
            Txt(tr("Everything else is under •••.", "Всё остальное под кнопкой •••."), 15)
        }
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
