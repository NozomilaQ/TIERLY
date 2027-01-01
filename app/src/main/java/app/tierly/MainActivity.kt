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
var openRequest by mutableStateOf<String?>(null)
var shortcut by mutableStateOf<String?>(null)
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

fun picture(c: android.content.Context, b: Board, style: Int, wide: Boolean, quality: Float, labels: Boolean, top: Int) =
    if (top == 1) drawTop(c, b, style == 1, labels, wide, tr("Top 5 · ", "Топ-5 · ") + b.name)
    else if (top == 2) drawYear(c, b.copy(items = b.items.filter { it.done > 0 && SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(it.done)) ==
        SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(b.date)) }.ifEmpty { b.items }), style == 1, labels, tr("My year ", "Итоги года ") + SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(b.date)),
        plural(b.items.size, "item", "картинка", "картинки", "картинок"))
    else drawBoard(c, b, style, meta(b, false), wide, quality, labels, look)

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
        if (intent.action == "app.tierly.OPEN") {
            openRequest = intent.getStringExtra("board")
            return
        }
        if (intent.action == "app.tierly.NEW" || intent.action == "app.tierly.ADD") {
            shortcut = intent.action
            return
        }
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
    var fx by remember { mutableStateOf(prefs.getBoolean("fx", true)) }
    var part by rememberSaveable { mutableStateOf(0) }
    remember { look = prefs.getInt("look", 0); accent = Color(prefs.getLong("accent", 0xFFA08FFF)); true }
    var unique by remember { mutableStateOf(prefs.getBoolean("unique", true)) }
    SideEffect { noCopies = unique }
    remember { ru = prefs.getBoolean("ru", Locale.getDefault().language == "ru"); true }
    fun put(k: String, v: Boolean) = prefs.edit().putBoolean(k, v).apply()
    val vibrator = remember { c.getSystemService(Vibrator::class.java) }
    buzz = { kind ->
        if (haptics) vibrator.vibrate(VibrationEffect.createPredefined(
            intArrayOf(VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_HEAVY_CLICK)[kind]))
    }
    val dark = if (theme == "auto") isSystemInDarkTheme() else theme == "dark"
    val skin = remember(dark, accent, look) { Skin(dark) }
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
        scope.launch(Dispatchers.IO) { delay(400); runCatching { updateWidget(c) } }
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
            var kind by remember { mutableStateOf(0) }
            var base by remember { mutableStateOf<List<Tier>?>(null) }
            Sheet(tr("New board", "Новая доска"), ::close, onOk = {
                if (name.isNotBlank()) {
                    val b = Board(uid(), name.trim(), base ?: listOf("S", "A", "B", "C", "D").mapIndexed { n, s -> Tier(s, BASE[n]) }, kind = KINDS[kind])
                    commit(boards + b)
                    openId = b.id
                }
            }) {
                Input(name, { name = it.take(60) }, tr("Board name", "Название доски"))
                Choice(kinds(), kind) { kind = it }
                templates(c).forEach { (title, tiers) ->
                    Pill(Modifier.fillMaxWidth(), main = base == tiers, onClick = { base = if (base == tiers) null else tiers }) {
                        Txt(tr("Tiers of ", "Тиры из «") + title + tr("", "»"), 13, 700, if (base == tiers) OnAccent else LocalSkin.current.fg)
                    }
                }
            }
        }
    }
    fun menu(b: Board) {
        dialog = {
            var name by remember { mutableStateOf(b.name) }
            var sure by remember { mutableStateOf(false) }
            var desc by remember { mutableStateOf(b.desc) }
            var shape by remember { mutableStateOf(b.shape) }
            var tint by remember { mutableStateOf(b.tint) }
            Sheet(b.name, ::close, onOk = { change(b.copy(name = name.ifBlank { b.name }, desc = desc, shape = shape, tint = tint)) }) {
                Input(name, { name = it.take(60) }, tr("Board name", "Название доски"))
                Input(desc, { desc = it.take(160) }, tr("Description", "Описание"), lines = 2)
                Choice(listOf(tr("Upright", "Вертикальные"), tr("Square", "Квадрат"), tr("Wide", "Широкие")), shape) { shape = it }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    (listOf(0L) + ACCENTS).forEach { colour ->
                        Box(Modifier.size(32.dp).press { tint = colour }.clip(CircleShape).background(if (colour == 0L) LocalSkin.current.button else Color(colour))
                            .border(if (tint == colour) 3.dp else 0.dp, if (tint == colour) LocalSkin.current.fg else Color.Transparent, CircleShape))
                    }
                }
                Pill(Modifier.fillMaxWidth(), onClick = { change(b.copy(pinned = !b.pinned)); close() }) {
                    Txt(if (b.pinned) tr("Unpin", "Открепить") else tr("Pin to top", "Закрепить"), 16, 800)
                }
                Pill(Modifier.fillMaxWidth(), onClick = {
                    commit(boards + b.copy(id = uid(), name = b.name + tr(" (copy)", " (копия)"), pinned = false, items = b.items.map { it.copy(id = uid()) }))
                    close()
                }) { Txt(tr("Duplicate", "Сделать копию"), 16, 800) }
                if (boards.size > 1) Pill(Modifier.fillMaxWidth(), onClick = {
                    close()
                    dialog = { ReorderSheet(boards, ::close) { commit(it) } }
                }) { Txt(tr("Board order", "Порядок досок"), 16, 800) }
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
    fun send(b: Board, style: Int, wide: Boolean, jpeg: Boolean, labels: Boolean, top: Int, tall: Boolean) {
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching { val made = picture(c, b, style, wide, if (low) .7f else 1f, labels, top)
                    savePicture(c, if (tall) story(made, style == 1) else made, jpeg) }.getOrNull()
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
            var tall by remember { mutableStateOf(false) }
            val preview by produceState<ImageBitmap?>(null, style, wide, labels, top) {
                value = withContext(Dispatchers.IO) { runCatching { picture(c, b, style, wide, .5f, labels, top).asImageBitmap() }.getOrNull() }
            }
            Sheet(tr("Export", "Экспорт"), ::close, ok = tr("Save and share", "Сохранить и отправить"), onOk = { send(b, style, wide, jpeg, labels, top, tall) }) {
                Box(Modifier.fillMaxWidth().height(180.dp).animateContentSize(), Alignment.Center) {
                    preview?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
                Choice(listOf(tr("Light", "Светлая"), tr("Dark", "Тёмная")), style) { style = it }
                Choice(listOf(tr("Vertical", "Вертикально"), tr("Horizontal", "Горизонтально")), if (wide) 1 else 0) { wide = it == 1 }
                Pill(Modifier.fillMaxWidth(), onClick = { more = !more }) { Txt((if (more) "▲  " else "▼  ") + tr("More options", "Дополнительно")) }
                if (more) {
                    Choice(listOf(tr("No text", "Без подписей"), tr("With text", "С подписями")), if (labels) 1 else 0) { labels = it == 1 }
                    Choice(listOf("PNG", "JPEG"), if (jpeg) 1 else 0) { jpeg = it == 1 }
                    Choice(listOf(tr("Normal", "Обычный"), tr("Story 9:16", "Сторис 9:16")), if (tall) 1 else 0) { tall = it == 1 }
                    Choice(listOf(tr("Whole list", "Весь список"), tr("Top 5", "Топ-5"), tr("My year", "Итоги")), top) { top = it }
                }
            }
        }
    }

    val addPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { shared = it }
    LaunchedEffect(openRequest) {
        val id = openRequest ?: return@LaunchedEffect
        openRequest = null
        if (boards.any { it.id == id }) {
            settings = false
            duel = null
            openId = id
        }
    }
    LaunchedEffect(shortcut) {
        val action = shortcut ?: return@LaunchedEffect
        shortcut = null
        settings = false
        openId = null
        if (action == "app.tierly.NEW") newBoard()
        else addPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    CompositionLocalProvider(LocalSkin provides skin) {
        BoxWithConstraints(Modifier.fillMaxSize().background(skin.bg)) {
            val max = ((minOf(maxWidth.value, 640f) - 120) / 34).toInt().coerceIn(3, 7)
            SideEffect { hazeTint = boards.find { it.id == openId }?.tint ?: 0L }
            val soft = if ((dialog != null || loading) && look != 2) 16.dp else 0.dp
            Box(Modifier.fillMaxSize().then(if (soft > 0.dp) Modifier.blur(soft) else Modifier)) {
            Haze()
            AnimatedContent(if (settings) "settings" else if (duel != null) "duel" else openId ?: "home", transitionSpec = {
                (fadeIn(tween(520, easing = Ease)) + scaleIn(spring(.9f, 170f), .92f, TransformOrigin(.5f, originY))) togetherWith fadeOut(tween(160))
            }, label = "screen") { screen ->
                val open = boards.find { it.id == screen }
                Box(Modifier.fillMaxSize()) {
                    if (screen == "settings") Page {
                        Pill(Modifier.size(48.dp), onClick = { settings = false }) { BackIcon() }
                        Txt(tr("Settings", "Настройки"), 32, 800, modifier = Modifier.padding(6.dp, 8.dp))
                        Choice(listOf(tr("Look", "Вид"), tr("Data", "Данные"), tr("About", "О нас")), part) { part = it }
                        if (part == 0) {
                            Group(tr("Style", "Стиль")) {
                                Box(Modifier.padding(10.dp)) {
                                    Choice(listOf(tr("Standard", "Стандартный"), tr("Neon", "Неон"), tr("Minimal", "Минимализм")), look) { look = it; prefs.edit().putInt("look", it).apply() }
                                }
                                Row(Modifier.fillMaxWidth().padding(14.dp), Arrangement.SpaceEvenly) {
                                    ACCENTS.forEach { colour ->
                                        Box(Modifier.size(38.dp).press { accent = Color(colour); prefs.edit().putLong("accent", colour).apply() }.clip(CircleShape).background(Color(colour))
                                            .border(if (accent == Color(colour)) 3.dp else 0.dp, if (accent == Color(colour)) LocalSkin.current.fg else Color.Transparent, CircleShape))
                                    }
                                }
                                Line(tr("Theme", "Тема"), when (theme) { "dark" -> tr("dark", "Тёмная"); "light" -> tr("light", "Светлая"); else -> tr("auto", "Как в системе") }) {
                                    theme = when (theme) { "auto" -> "dark"; "dark" -> "light"; else -> "auto" }
                                    prefs.edit().putString("theme", theme).apply()
                                }
                                Line(tr("Language", "Язык"), tr("English", "Русский")) { ru = !ru; put("ru", ru) }
                            }
                            Group(tr("Behaviour", "Поведение")) {
                                Line(tr("Haptics", "Вибрация"), toggle = haptics) { haptics = !haptics; put("haptics", haptics) }
                                Line(tr("Sounds and sparks", "Звуки и искры"), toggle = fx) { fx = !fx; put("fx", fx) }
                                Line(tr("No duplicates", "Запрет дубликатов"), toggle = unique) { unique = !unique; noCopies = unique; put("unique", unique) }
                                Line(tr("Touch protection", "Защита от касаний"), toggle = guard) { guard = !guard; put("guard", guard) }
                            }
                        } else if (part == 1) {
                            Group(tr("Copies", "Копии")) {
                                Line(tr("Auto copy", "Автокопия"), toggle = auto, onSwitch = { auto = !auto; put("auto", auto) }) { folder.launch(null) }
                                val last = prefs.getLong("autoAt", 0)
                                Line(tr("Restore last copy", "Вернуть из автокопии"), if (last == 0L) tr("none", "нет") else SimpleDateFormat("d MMM", if (ru) Locale("ru") else Locale.ENGLISH).format(Date(last))) {
                                    prefs.getString("autoUri", null)?.let { old ->
                                        scope.launch {
                                            val found = withContext(Dispatchers.IO) { restore(c, android.net.Uri.parse(old)) }
                                            if (found == null) info(tr("Restore failed", "Не удалось восстановить"), tr("The copy is no longer there.", "Копии больше нет на месте."))
                                            else dialog = { Sheet(tr("Replace all boards?", "Заменить все доски?"), ::close, onOk = { commit(found) }) { Txt(tr("Current boards will be replaced.", "Текущие доски заменятся копией.")) } }
                                        }
                                    }
                                }
                                Line(tr("Back up boards", "Резервная копия")) { saver.launch("tierly-backup.json") }
                                Line(tr("Restore backup", "Восстановить копию")) { opener.launch(arrayOf("*/*")) }
                            }
                            Group(tr("Other", "Прочее")) {
                                Line(tr("Trash", "Корзина")) { trash() }
                                Line(tr("Export quality", "Качество экспорта"), if (low) tr("Standard", "Обычное") else tr("High", "Высокое")) { low = !low; put("low", low) }
                            }
                        } else Group(tr("About", "О приложении")) {
                            val here = remember { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "" }
                            Line(tr("Check for update", "Проверить обновление"), here) {
                                scope.launch {
                                    val found = withContext(Dispatchers.IO) { latestRelease() }
                                    if (found == null) info(tr("No connection", "Нет связи"), tr("Could not ask GitHub.", "Не удалось спросить GitHub."))
                                    else if (!newer(found.first, here)) info(tr("Up to date", "Всё свежее"), tr("You have the newest version.", "У вас последняя версия."))
                                    else dialog = { Sheet(tr("Version ", "Версия ") + found.first, ::close, ok = tr("Download", "Скачать"), onOk = { runCatching { links.openUri(found.second) } }) {
                                        Txt(tr("The APK opens in the browser. Install it over the app.", "APK откроется в браузере. Установите поверх приложения.")) } }
                                }
                            }
                            Line(tr("Send feedback", "Отправить отзыв")) { runCatching { links.openUri("https://t.me/deadweight225") } }
                            Line(tr("Privacy policy", "Конфиденциальность")) {
                                info(tr("Privacy policy", "Конфиденциальность"), tr("Your boards and pictures are stored only on this device. Web search and TierMaker open their sites.",
                                    "Доски и картинки хранятся только на этом устройстве. Поиск и TierMaker открывают свои сайты."))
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
                        guard = guard, ask = { dialog = it }, close = ::close, create = { commit(boards + it); openId = it.id }, duel = { duel = open.id }, view = { item ->
                            fun update(f: (List<Item>) -> List<Item>) { boards.find { it.id == open.id }?.let { change(it.copy(items = f(it.items))) } }
                            dialog = {
                                PictureSheet(item, open.kind, ::close, { made -> update { list -> list.map { if (it.id == made.id) made.copy(tier = it.tier) else it } } }) {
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
                            Row(Modifier.padding(8.dp, 4.dp, 8.dp, 0.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Logo(); Title() }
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
            tiermaker?.let { link -> TierMaker(link, { tiermaker = null }) { board ->
                commit(boards + board)
                tiermaker = null
                openId = board.id
                dialog = {
                    var kind by remember { mutableStateOf(0) }
                    Sheet(tr("Category", "Категория"), ::close, cancel = false, onOk = {
                        boards.find { it.id == board.id }?.let { change(it.copy(kind = KINDS[kind])) }
                    }) { Choice(kinds(), kind) { kind = it } }
                }
            } }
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
