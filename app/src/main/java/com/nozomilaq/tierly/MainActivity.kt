package com.nozomilaq.tierly

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val PREFS = "tierly_preferences"
private const val LISTS_KEY = "tier_lists"
private const val THEME_KEY = "theme_mode"

private data class TierRow(val name: String, val color: Long, val items: List<String>)
private data class TierList(
    val id: String,
    val title: String,
    val images: List<String> = emptyList(),
    val rows: List<TierRow> = emptyList()
)
private data class Palette(
    val background: Color, val surface: Color, val elevated: Color, val text: Color,
    val muted: Color, val accent: Color, val border: Color, val gradient: List<Color>
)

private val classicPalette = Palette(
    Color(0xFFF3F5FA), Color(0xCFFFFFFF), Color(0xDDE9ECF5), Color(0xFF171923),
    Color(0xFF858A9B), Color(0xFF536DFE), Color(0xBFE3E6EF),
    listOf(Color(0xFFF7F8FC), Color(0xFFEFF1F8))
)
private val darkPalette = Palette(
    Color(0xFF101116), Color(0xB31B1D25), Color(0xCC252834), Color(0xFFF2F3F8),
    Color(0xFFA5A9B8), Color(0xFF818CF8), Color(0x80343847),
    listOf(Color(0xFF101116), Color(0xFF171827))
)
private val neonPalette = Palette(
    Color(0xFF090713), Color(0xB3151126), Color(0xCC21183A), Color(0xFFF7F1FF),
    Color(0xFFB8AFCF), Color(0xFFB78CFF), Color(0x806946A8),
    listOf(Color(0xFF090713), Color(0xFF17102C), Color(0xFF101A35))
)

private val tierColors = listOf(
    0xFFFF668A, 0xFFFFA45B, 0xFFFFD66E, 0xFF70CDA2, 0xFF73A9F5,
    0xFFB78CFF, 0xFF8C96A8, 0xFFFF83C7, 0xFF63D5D0, 0xFFB7C86B
)
private fun loadLists(context: Context): List<TierList> = runCatching {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LISTS_KEY, "[]") ?: "[]"
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { i ->
        val item = array.optJSONObject(i) ?: return@mapNotNull null
        val images = item.optJSONArray("images") ?: JSONArray()
        val rowsJson = item.optJSONArray("rows") ?: JSONArray()
        val rows = (0 until rowsJson.length()).mapNotNull { j ->
            val row = rowsJson.optJSONObject(j) ?: return@mapNotNull null
            val entries = row.optJSONArray("items") ?: JSONArray()
            TierRow(row.optString("name"), row.optLong("color"),
                (0 until entries.length()).map { entries.optString(it) })
        }
        TierList(item.optString("id"), item.optString("title"),
            (0 until images.length()).map { images.optString(it) }, rows)
    }
}.getOrDefault(emptyList())

private fun saveLists(context: Context, lists: List<TierList>) {
    val array = JSONArray()
    lists.forEach { list ->
        val images = JSONArray().also { out -> list.images.forEach(out::put) }
        val rows = JSONArray()
        list.rows.forEach { row ->
            rows.put(JSONObject().put("name", row.name).put("color", row.color)
                .put("items", JSONArray().also { out -> row.items.forEach(out::put) }))
        }
        array.put(JSONObject().put("id", list.id).put("title", list.title).put("images", images).put("rows", rows))
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(LISTS_KEY, array.toString()).apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TierlyApp() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TierlyApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var themeMode by remember { mutableStateOf(prefs.getInt(THEME_KEY, 1)) }
    val lists = remember {
        mutableStateListOf<TierList>().apply { addAll(loadLists(context)) }
    }
    var openedId by remember { mutableStateOf<String?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var createOpen by remember { mutableStateOf(false) }
    var pendingTemplate by remember { mutableStateOf("classic") }
    var newTitle by remember { mutableStateOf("") }
    var tierDialogIndex by remember { mutableStateOf<Int?>(null) }
    var tierNameDraft by remember { mutableStateOf("") }
    var tierColorDraft by remember { mutableStateOf(tierColors[0]) }
    var draggedUri by remember { mutableStateOf<String?>(null) }
    val rowBounds = remember { mutableStateMapOf<Int, Rect>() }
    val itemBounds = remember { mutableStateMapOf<Pair<Int, Int>, Rect>() }
    val list = lists.firstOrNull { it.id == openedId }
    val palette = when (themeMode) { 0 -> classicPalette; 2 -> neonPalette; else -> darkPalette }
    val dark = themeMode != 0
    val scheme = if (dark) darkColorScheme(primary = palette.accent, background = palette.background,
        surface = palette.surface, onBackground = palette.text, onSurface = palette.text)
    else lightColorScheme(primary = palette.accent, background = palette.background,
        surface = palette.surface, onBackground = palette.text, onSurface = palette.text)

    fun updateList(transform: (TierList) -> TierList) {
        val index = lists.indexOfFirst { it.id == openedId }
        if (index >= 0) {
            lists[index] = transform(lists[index])
            saveLists(context, lists)
        }
    }

    fun finishDrop(uri: String, dropX: Float, dropY: Float) {
        val targetIndex = rowBounds.entries.firstOrNull { (_, rect) ->
            dropY >= rect.top && dropY <= rect.bottom
        }?.key
        if (targetIndex != null) {
            updateList { current ->
                if (targetIndex !in current.rows.indices) return@updateList current
                val centers = itemBounds.entries
                    .filter { (key, _) -> key.first == targetIndex }
                    .filter { (key, _) -> current.rows[targetIndex].items.getOrNull(key.second) != uri }
                    .sortedBy { it.key.second }
                    .map { it.value.center }
                val rows = current.rows.map { row ->
                    row.copy(items = row.items.filterNot { it == uri })
                }.toMutableList()
                val target = rows[targetIndex]
                val insertion = insertionIndexForDrop(
                    centers.map { it.x to it.y }, dropX, dropY
                ).coerceIn(0, target.items.size)
                rows[targetIndex] = target.copy(items = target.items.toMutableList().apply {
                    add(insertion, uri)
                })
                current.copy(images = current.images - uri, rows = rows)
            }
        }
        draggedUri = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            updateList { it.copy(images = (it.images + uris.map(Uri::toString)).distinct()) }
        }
    }

    MaterialTheme(colorScheme = scheme) {
        if (createOpen) {
            AlertDialog(
                onDismissRequest = { createOpen = false },
                title = { Text("Новая доска") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Выбери макет — все тиры и цвета можно изменить позже.", color = palette.muted, fontSize = 13.sp)
                        OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Название доски") }, singleLine = true)
                        listOf("classic" to "Классический · S / A / B / C / D", "likes" to "Нравится / не нравится", "food" to "Еда и снеки", "movies" to "Фильмы и сериалы", "blank" to "Пустая доска").forEach { (key, label) ->
                            Surface(onClick = { pendingTemplate = key }, shape = RoundedCornerShape(13.dp), color = if (pendingTemplate == key) palette.accent.copy(alpha = 0.18f) else palette.elevated, border = androidx.compose.foundation.BorderStroke(1.dp, if (pendingTemplate == key) palette.accent else palette.border)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (pendingTemplate == key) "●" else "○", color = palette.accent); Spacer(Modifier.width(10.dp)); Text(label, color = palette.text, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(enabled = newTitle.isNotBlank(), onClick = {
                    val names = when (pendingTemplate) { "likes" -> listOf("❤️", "👍", "🤔", "👎", "❌"); "movies" -> listOf("Шедевр", "Отлично", "Хорошо", "Средне", "Слабо"); "blank" -> emptyList(); else -> listOf("S", "A", "B", "C", "D") }
                    val created = TierList(UUID.randomUUID().toString(), newTitle.trim(), rows = names.mapIndexed { i, name -> TierRow(name, tierColors[i], emptyList()) })
                    lists.add(0, created); saveLists(context, lists); openedId = created.id; newTitle = ""; createOpen = false
                }) { Text("Создать доску") } },
                dismissButton = { TextButton(onClick = { createOpen = false }) { Text("Отмена") } },
                containerColor = palette.elevated, titleContentColor = palette.text, textContentColor = palette.muted
            )
        }

        tierDialogIndex?.let { index ->
            AlertDialog(
                onDismissRequest = { tierDialogIndex = null },
                title = { Text(if (index < (list?.rows?.size ?: 0)) "Изменить тир" else "Новый тир") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(value = tierNameDraft, onValueChange = { tierNameDraft = it },
                            label = { Text("Название / буква") }, singleLine = true)
                        Text("Цвет ряда", color = palette.muted, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tierColors.forEach { color ->
                                Box(Modifier.size(27.dp).clip(RoundedCornerShape(9.dp))
                                    .background(Color(color))
                                    .border(if (tierColorDraft == color) 3.dp else 0.dp,
                                        palette.text.copy(alpha = 0.8f), RoundedCornerShape(9.dp))
                                    .clickable { tierColorDraft = color }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = tierNameDraft.isNotBlank(), onClick = {
                        updateList { current ->
                            val rows = current.rows.toMutableList()
                            val row = TierRow(tierNameDraft.trim(), tierColorDraft, emptyList())
                            if (index < rows.size) rows[index] = rows[index].copy(name = row.name, color = row.color)
                            else rows.add(row)
                            current.copy(rows = rows)
                        }
                        tierDialogIndex = null
                    }) { Text("Сохранить") }
                },
                dismissButton = {
                    Row {
                        if (index < (list?.rows?.size ?: 0)) {
                            TextButton(onClick = {
                                updateList { current -> current.copy(rows = current.rows.filterIndexed { i, _ -> i != index }) }
                                tierDialogIndex = null
                            }) { Text("Удалить тир") }
                        }
                        TextButton(onClick = { tierDialogIndex = null }) { Text("Отмена") }
                    }
                },
                containerColor = palette.surface, titleContentColor = palette.text, textContentColor = palette.muted
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            floatingActionButton = { }
        ) { padding ->
            Column(Modifier.fillMaxSize().background(Brush.verticalGradient(palette.gradient))
                .padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.tierly_logo),
                        contentDescription = "TIERLY",
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("TIERLY", color = palette.text, fontSize = 27.sp,
                            fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
                        Text(if (list != null) "Редактор рейтинга" else if (settingsOpen) "Настройки" else "Твои рейтинги",
                            color = palette.muted, fontSize = 13.sp)
                    }
                    if (list == null) {
                        IconButton(onClick = { settingsOpen = !settingsOpen }) {
                            Icon(Icons.Outlined.Settings, "Настройки", tint = palette.text)
                        }
                    } else {
                        IconButton(onClick = { openedId = null; rowBounds.clear(); itemBounds.clear() }) {
                            Icon(Icons.Outlined.ArrowBack, "Назад", tint = palette.text)
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))

                when {
                    settingsOpen && list == null -> {
                        Text("Настройки", color = palette.text, fontSize = 27.sp, fontWeight = FontWeight.Black)
                        Text("Всё необходимое — в одном месте", color = palette.muted, fontSize = 13.sp)
                        Spacer(Modifier.height(20.dp))
                        SettingsPanel("ВНЕШНИЙ ВИД", palette) {
                            Text("Тема оформления", color = palette.text, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            ThemeChoice("Classic", "Светлая и спокойная", 0, themeMode, palette) { themeMode = 0; prefs.edit().putInt(THEME_KEY, 0).apply() }
                            ThemeChoice("Dark", "Тёмная и минималистичная", 1, themeMode, palette) { themeMode = 1; prefs.edit().putInt(THEME_KEY, 1).apply() }
                            ThemeChoice("Neon Glass", "Полупрозрачное стекло с неоновым свечением", 2, themeMode, palette) { themeMode = 2; prefs.edit().putInt(THEME_KEY, 2).apply() }
                        }
                        SettingsPanel("РЕДАКТОР", palette) {
                            SettingsLine("Перетаскивание", "Удерживай изображение и перемещай между рангами", palette)
                            SettingsLine("Автосохранение", "Изменения досок сохраняются автоматически", palette)
                            SettingsLine("Изображения", "Добавление через системную галерею Android", palette)
                        }
                        SettingsPanel("ДАННЫЕ И ПРИЛОЖЕНИЕ", palette) {
                            SettingsLine("Хранение", "Доски хранятся локально на устройстве", palette)
                            SettingsLine("Конфиденциальность", "Без аккаунта и облачной синхронизации", palette)
                            SettingsLine("О TIERLY", "Offline-first редактор тир-листов · Test 7", palette)
                        }
                    }
                    list == null -> {
                        Text("ТВОИ ДОСКИ · ${lists.size}", color = palette.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Spacer(Modifier.height(13.dp))
                        Surface(onClick = { newTitle = ""; pendingTemplate = "classic"; createOpen = true }, shape = RoundedCornerShape(18.dp), color = palette.accent, contentColor = Color.White) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(9.dp)); Text("Новая доска", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                        Spacer(Modifier.height(15.dp))
                        lists.forEach { board ->
                            Card(onClick = { openedId = board.id; settingsOpen = false },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 13.dp).animateContentSize(),
                                shape = RoundedCornerShape(25.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 16.dp)) {
                                    Text(board.title, color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    Text("${board.rows.sumOf { it.items.size }} элементов · ${board.rows.size} тиров",
                                        color = palette.muted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    else -> {
                        Text(list.title, color = palette.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("Удерживай картинку и перетащи её в нужный ряд.", color = palette.muted, fontSize = 13.sp)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                            SoftAction("Добавить картинки", palette, onClick = {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }, icon = { Icon(Icons.Outlined.Image, null) })
                            SoftAction("Добавить тир", palette, onClick = {
                                tierNameDraft = ""; tierColorDraft = tierColors[(list.rows.size % tierColors.size)]
                                tierDialogIndex = list.rows.size
                            }, icon = { Icon(Icons.Outlined.Add, null) })
                        }
                        Spacer(Modifier.height(15.dp))
                        list.rows.forEachIndexed { rowIndex, row ->
                            val hovered = draggedUri != null
                            Column(
                                Modifier.fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .onGloballyPositioned { coords ->
                                        val p = coords.positionInRoot()
                                        rowBounds[rowIndex] = Rect(
                                            p.x, p.y, p.x + coords.size.width, p.y + coords.size.height
                                        )
                                    }
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.surface.copy(alpha = 0.96f))
                                    .border(
                                        1.dp,
                                        if (hovered) Color(row.color).copy(alpha = 0.75f) else palette.border,
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(9.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Box(
                                        Modifier.size(width = 48.dp, height = 64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(row.color)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(row.name, color = Color(0xFF18131E), fontSize = 19.sp,
                                            fontWeight = FontWeight.Black)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        if (row.items.isEmpty()) {
                                            Box(Modifier.fillMaxWidth().height(64.dp),
                                                contentAlignment = Alignment.CenterStart) {
                                                Text("Перетащи сюда", color = palette.muted, fontSize = 12.sp)
                                            }
                                        } else {
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                verticalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                row.items.forEachIndexed { itemIndex, item ->
                                                    Box(Modifier.onGloballyPositioned { coords ->
                                                        val p = coords.positionInRoot()
                                                        itemBounds[rowIndex to itemIndex] = Rect(
                                                            p.x, p.y, p.x + coords.size.width, p.y + coords.size.height
                                                        )
                                                    }) {
                                                        if (item.startsWith("content://") || item.startsWith("file://")) {
                                                            DraggableImage(item, palette, compact = true,
                                                                onStart = { draggedUri = item },
                                                                onFinish = { x, y -> finishDrop(item, x, y) },
                                                                onCancel = { draggedUri = null })
                                                        } else {
                                                            Surface(
                                                                shape = RoundedCornerShape(10.dp),
                                                                color = palette.elevated,
                                                                border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)
                                                            ) {
                                                                Text(item, color = palette.text, fontSize = 11.sp,
                                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            tierNameDraft = row.name
                                            tierColorDraft = row.color
                                            tierDialogIndex = rowIndex
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) { Text("•••", color = palette.muted, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                        if (list.images.isNotEmpty()) {
                            Text("КАРТИНКИ · ${list.images.size}", color = palette.muted,
                                fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                list.images.forEach { uri ->
                                    DraggableImage(uri, palette, onStart = { draggedUri = uri },
                                        onFinish = { x, y -> finishDrop(uri, x, y) },
                                        onCancel = { draggedUri = null })
                                }
                            }
                            Spacer(Modifier.height(17.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Удерживай изображение, чтобы переместить его. Карточки автоматически переносятся на новую строку.",
                            color = palette.muted, fontSize = 12.sp
                        )
                    }
                }
                Spacer(Modifier.height(90.dp))
            }
        }
    }
}

internal fun insertionIndexForDrop(
    centers: List<Pair<Float, Float>>,
    dropX: Float,
    dropY: Float
): Int {
    if (centers.isEmpty()) return 0
    val nearest = centers.indices.minByOrNull { index ->
        val dx = centers[index].first - dropX
        val dy = centers[index].second - dropY
        dx * dx + dy * dy
    } ?: return 0
    return if (dropX >= centers[nearest].first) nearest + 1 else nearest
}

@Composable
private fun DraggableImage(
    uri: String, palette: Palette, compact: Boolean = false,
    onStart: () -> Unit, onFinish: (Float, Float) -> Unit, onCancel: () -> Unit
) {
    var dragging by remember(uri) { mutableStateOf(false) }
    var origin by remember(uri) { mutableStateOf(Offset.Zero) }
    var lastPosition by remember(uri) { mutableStateOf(Offset.Zero) }
    val currentOrigin by rememberUpdatedState(origin)
    val scale by animateFloatAsState(if (dragging) 1.08f else 1f, label = "dragScale")
    AsyncImage(
        model = uri, contentDescription = "Перетаскиваемое изображение",
        modifier = Modifier.size(if (compact) 58.dp else 76.dp)
            .scale(scale).clip(RoundedCornerShape(if (compact) 11.dp else 15.dp))
            .border(1.dp, palette.border, RoundedCornerShape(if (compact) 11.dp else 15.dp))
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(uri) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        dragging = true
                        lastPosition = currentOrigin + offset
                        onStart()
                    },
                    onDragEnd = { dragging = false; onFinish(lastPosition.x, lastPosition.y) },
                    onDragCancel = { dragging = false; onCancel() },
                    onDrag = { change, _ ->
                        lastPosition = currentOrigin + change.position
                        change.consume()
                    }
                )
            }
    )
}

@Composable
private fun SoftAction(label: String, palette: Palette, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp),
        color = palette.surface, border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)) {
        Row(Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            icon()
            Text(label, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TierlyMark(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(16.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF201A34), Color(0xFF111827))))
        .border(1.dp, Color(0xFF8C72D9).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .padding(horizontal = 7.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            tierColors.take(5).forEachIndexed { index, color ->
                Box(Modifier.fillMaxWidth(if (index % 2 == 0) 0.92f else 0.78f)
                    .height(5.dp).clip(RoundedCornerShape(50)).background(Color(color)))
            }
        }
    }
}

@Composable
private fun SettingsPanel(title: String, palette: Palette, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(RoundedCornerShape(22.dp))
        .background(palette.surface.copy(alpha = 0.88f))
        .border(1.dp, palette.border, RoundedCornerShape(22.dp))
        .padding(15.dp).animateContentSize()) {
        Text(title, color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun SettingsLine(title: String, subtitle: String, palette: Palette) {
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(title, color = palette.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, color = palette.muted, fontSize = 12.sp)
    }
}

@Composable
private fun ThemeChoice(title: String, subtitle: String, mode: Int, selected: Int,
                        palette: Palette, onClick: () -> Unit) {
    val active = mode == selected
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(
                when (mode) {
                    0 -> Brush.linearGradient(listOf(Color(0xFFF3F5FA), Color(0xFFBFC8E8)))
                    1 -> Brush.linearGradient(listOf(Color(0xFF101116), Color(0xFF41465D)))
                    else -> Brush.linearGradient(listOf(Color(0xFF110A24), Color(0xFF8655E8), Color(0xFF347DFF)))
                }))
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = palette.text, fontWeight = FontWeight.Bold)
                Text(subtitle, color = palette.muted, fontSize = 12.sp)
            }
            if (active) Text("✓", color = palette.accent, fontSize = 20.sp)
        }
    }
}
