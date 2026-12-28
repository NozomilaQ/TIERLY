package com.nozomilaq.tierly

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
private data class TierList(val id: String, val title: String, val images: List<String> = emptyList(), val rows: List<TierRow> = emptyList())
private data class Palette(val background: Color, val surface: Color, val elevated: Color, val text: Color, val muted: Color, val accent: Color, val border: Color, val gradient: List<Color>)

private val classicPalette = Palette(Color(0xFFF4F4F8), Color.White, Color(0xFFEDEEF5), Color(0xFF171722), Color(0xFF858596), Color(0xFF9D87FF), Color(0xFFD8D7E2), listOf(Color(0xFFEDE9FF), Color(0xFFF7F5FC), Color(0xFFF4F4F8)))
private val darkPalette = Palette(Color(0xFF09090D), Color(0xFF222229), Color(0xFF303039), Color(0xFFF4F1FA), Color(0xFFAAA7B8), Color(0xFFA18BFF), Color(0xFF45434F), listOf(Color(0xFF25213D), Color(0xFF12121A), Color(0xFF09090D)))
private val tierColors = listOf(0xFFFF6B5E, 0xFFFFA638, 0xFFF6D547, 0xFF70C96B, 0xFF55A8FA, 0xFFB18AFF, 0xFFCE5E9A, 0xFF58C6A0, 0xFF8A71E8, 0xFFB7A16B)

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
            TierRow(row.optString("name"), row.optLong("color"), (0 until entries.length()).map { entries.optString(it) })
        }
        TierList(item.optString("id"), item.optString("title"), (0 until images.length()).map { images.optString(it) }, rows)
    }
}.getOrDefault(emptyList())

private fun saveLists(context: Context, lists: List<TierList>) {
    val array = JSONArray()
    lists.forEach { board ->
        val rows = JSONArray()
        board.rows.forEach { row ->
            rows.put(JSONObject().put("name", row.name).put("color", row.color).put("items", JSONArray().also { out -> row.items.forEach(out::put) }))
        }
        array.put(JSONObject().put("id", board.id).put("title", board.title).put("images", JSONArray().also { out -> board.images.forEach(out::put) }).put("rows", rows))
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
    var theme by remember { mutableStateOf(prefs.getInt(THEME_KEY, 1)) }
    val boards = remember { mutableStateListOf<TierList>().apply { addAll(loadLists(context)) } }
    var opened by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    var template by remember { mutableStateOf("classic") }
    var titleDraft by remember { mutableStateOf("") }
    var tierIndex by remember { mutableStateOf<Int?>(null) }
    var tierName by remember { mutableStateOf("") }
    var tierColor by remember { mutableStateOf(tierColors[0]) }
    var showTitles by remember { mutableStateOf(prefs.getBoolean("show_titles", false)) }
    var haptics by remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    var language by remember { mutableStateOf(prefs.getString("language", "English") ?: "English") }
    var quality by remember { mutableStateOf(prefs.getString("quality", "High") ?: "High") }
    var dragged by remember { mutableStateOf<String?>(null) }
    val rowBounds = remember { mutableStateMapOf<Int, Rect>() }
    val itemBounds = remember { mutableStateMapOf<Pair<Int, Int>, Rect>() }
    val current = boards.firstOrNull { it.id == opened }
    val palette = if (theme == 0) classicPalette else darkPalette
    val scheme = if (theme == 0) lightColorScheme(primary = palette.accent, background = palette.background, surface = palette.surface, onBackground = palette.text, onSurface = palette.text)
        else darkColorScheme(primary = palette.accent, background = palette.background, surface = palette.surface, onBackground = palette.text, onSurface = palette.text)

    fun persist() = saveLists(context, boards.toList())
    fun updateBoard(change: (TierList) -> TierList) {
        val i = boards.indexOfFirst { it.id == opened }
        if (i >= 0) { boards[i] = change(boards[i]); persist() }
    }
    fun drop(uri: String, x: Float, y: Float) {
        val target = rowBounds.entries.firstOrNull { y >= it.value.top && y <= it.value.bottom }?.key
        if (target != null) updateBoard { board ->
            if (target !in board.rows.indices) return@updateBoard board
            val rows = board.rows.map { it.copy(items = it.items.filterNot { value -> value == uri }) }.toMutableList()
            val centers = itemBounds.entries.filter { it.key.first == target }.sortedBy { it.key.second }
                .filter { board.rows[target].items.getOrNull(it.key.second) != uri }.map { it.value.center }
            val at = insertionIndexForDrop(centers.map { it.x to it.y }, x, y).coerceIn(0, rows[target].items.size)
            rows[target] = rows[target].copy(items = rows[target].items.toMutableList().apply { add(at, uri) })
            board.copy(images = board.images.filterNot { it == uri }, rows = rows)
        }
        dragged = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri -> runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            updateBoard { it.copy(images = (it.images + uris.map(Uri::toString)).distinct()) }
        }
    }

    MaterialTheme(colorScheme = scheme) {
        if (create) AlertDialog(
            onDismissRequest = { create = false },
            title = { Text("New board") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(titleDraft, { titleDraft = it }, label = { Text("Board name") }, singleLine = true)
                    listOf("classic" to "Classic · S / A / B / C / D", "likes" to "Love / Like / Skip", "food" to "Snack shelf", "blank" to "Blank board").forEach { entry ->
                        Surface(onClick = { template = entry.first }, color = if (template == entry.first) palette.accent.copy(alpha = .18f) else palette.elevated, shape = RoundedCornerShape(14.dp)) {
                            Text((if (template == entry.first) "●  " else "○  ") + entry.second, Modifier.fillMaxWidth().padding(13.dp), color = palette.text)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = titleDraft.isNotBlank(), onClick = {
                    val names = when (template) { "likes" -> listOf("Love", "Like", "Maybe", "Skip"); "food" -> listOf("S", "A", "B", "C", "D"); "blank" -> emptyList(); else -> listOf("S", "A", "B", "C", "D") }
                    val made = TierList(UUID.randomUUID().toString(), titleDraft.trim(), rows = names.mapIndexed { i, n -> TierRow(n, tierColors[i], emptyList()) })
                    boards.add(0, made); persist(); expanded = made.id; create = false; titleDraft = ""
                }) { Text("Create board") }
            },
            dismissButton = { TextButton(onClick = { create = false }) { Text("Cancel") } },
            containerColor = palette.elevated
        )

        tierIndex?.let { index ->
            AlertDialog(
                onDismissRequest = { tierIndex = null },
                title = { Text(if (index < (current?.rows?.size ?: 0)) "Edit tier" else "New tier") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(tierName, { tierName = it }, label = { Text("Tier name") }, singleLine = true)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tierColors.forEach { c ->
                                Box(Modifier.size(29.dp).clip(RoundedCornerShape(9.dp)).background(Color(c))
                                    .border(if (tierColor == c) 3.dp else 0.dp, palette.text, RoundedCornerShape(9.dp))
                                    .clickable { tierColor = c })
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = tierName.isNotBlank(), onClick = {
                        updateBoard { board ->
                            val rows = board.rows.toMutableList()
                            if (index < rows.size) rows[index] = rows[index].copy(name = tierName.trim(), color = tierColor)
                            else rows.add(TierRow(tierName.trim(), tierColor, emptyList()))
                            board.copy(rows = rows)
                        }
                        tierIndex = null
                    }) { Text("Save") }
                },
                dismissButton = {
                    Row {
                        if (index < (current?.rows?.size ?: 0)) TextButton(onClick = {
                            updateBoard { it.copy(rows = it.rows.filterIndexed { i, _ -> i != index }) }; tierIndex = null
                        }) { Text("Delete") }
                        TextButton(onClick = { tierIndex = null }) { Text("Cancel") }
                    }
                },
                containerColor = palette.surface
            )
        }

        Scaffold(containerColor = Color.Transparent) { insets ->
            Column(Modifier.fillMaxSize().background(Brush.verticalGradient(palette.gradient)).padding(insets)) {
                AnimatedContent(
                    targetState = if (settings && opened == null) "settings" else if (opened != null) "editor" else "home",
                    transitionSpec = { (fadeIn() + scaleIn(initialScale = .985f)).togetherWith(fadeOut() + scaleOut(targetScale = .99f)) },
                    label = "screens"
                ) { screen ->
                    when (screen) {
                        "settings" -> SettingsScreen(
                            palette, theme, language, showTitles, haptics, quality,
                            { settings = false },
                            { theme = it; prefs.edit().putInt(THEME_KEY, it).apply() },
                            { language = it; prefs.edit().putString("language", it).apply() },
                            { showTitles = it; prefs.edit().putBoolean("show_titles", it).apply() },
                            { haptics = it; prefs.edit().putBoolean("haptics", it).apply() },
                            { quality = it; prefs.edit().putString("quality", it).apply() }
                        )
                        "editor" -> current?.let { board ->
                            EditorScreen(
                                board, palette, showTitles, dragged, rowBounds, itemBounds,
                                { opened = null; rowBounds.clear(); itemBounds.clear() },
                                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                { tierName = ""; tierColor = tierColors[board.rows.size % tierColors.size]; tierIndex = board.rows.size },
                                { i, row -> tierName = row.name; tierColor = row.color; tierIndex = i },
                                { uri, x, y -> drop(uri, x, y) }, { dragged = it }, { dragged = null },
                                { exportTierList(context, board, quality) }
                            )
                        }
                        else -> HomeScreen(
                            boards.toList(), expanded, palette,
                            { settings = true },
                            { titleDraft = ""; template = "classic"; create = true },
                            { id -> expanded = if (expanded == id) null else id },
                            { id -> opened = id; expanded = null; settings = false },
                            { id -> boards.removeAll { it.id == id }; if (expanded == id) expanded = null; persist() }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeScreen(
    boards: List<TierList>, expanded: String?, palette: Palette,
    onSettings: () -> Unit, onNew: () -> Unit, onExpand: (String) -> Unit,
    onOpen: (String) -> Unit, onDelete: (String) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(76.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(82.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF201A38)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(39.dp).clip(RoundedCornerShape(13.dp)).background(palette.accent))
                    Box(Modifier.padding(top = 25.dp).size(48.dp, 28.dp).border(5.dp, Color(0xFFFFC13D), RoundedCornerShape(13.dp)))
                }
                Spacer(Modifier.width(20.dp))
                Text("Tierly", color = palette.text, fontSize = 46.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp)
            }
            Text("Your boards · " + boards.size, Modifier.padding(top = 10.dp), color = palette.muted, fontSize = 20.sp)
            Spacer(Modifier.height(55.dp))
            boards.forEach { board ->
                val isExpanded = expanded == board.id
                Card(
                    onClick = { onExpand(board.id) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).animateContentSize(spring()),
                    shape = RoundedCornerShape(32.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    elevation = CardDefaults.cardElevation(0.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        if (isExpanded) {
                            TierPreview(board, palette, onClick = { onOpen(board.id) })
                            Spacer(Modifier.height(16.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clickable { onOpen(board.id) }) {
                                    Text(board.title, color = palette.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text(board.rows.sumOf { it.items.size }.toString() + " items · " + board.rows.size + " tiers", color = palette.muted)
                                }
                                IconButton(onClick = { onDelete(board.id) }) { Icon(Icons.Outlined.Delete, "Delete", tint = palette.muted) }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BoardStack(board)
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(board.title, color = palette.text, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text(board.rows.sumOf { it.items.size }.toString() + " items · " + board.rows.size + " tiers", color = palette.muted, fontSize = 14.sp)
                                }
                                IconButton(onClick = { onExpand(board.id) }) { Icon(Icons.Outlined.MoreHoriz, "Expand", tint = palette.text) }
                            }
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                board.rows.forEach { row -> Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(Color(row.color))) }
                            }
                        }
                    }
                }
            }
            if (boards.isEmpty()) Text("Create your first tier list", color = palette.muted, modifier = Modifier.padding(24.dp))
            Spacer(Modifier.height(18.dp))
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 22.dp), shape = RoundedCornerShape(48.dp), color = palette.surface, border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = onSettings, modifier = Modifier.size(82.dp), shape = CircleShape, color = palette.elevated) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Tune, "Settings", tint = palette.text, modifier = Modifier.size(29.dp)) }
                }
                Spacer(Modifier.width(9.dp))
                Surface(onClick = onNew, modifier = Modifier.weight(1f).height(82.dp), shape = RoundedCornerShape(42.dp), color = palette.accent) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Outlined.Add, null, tint = Color(0xFF17132B))
                        Spacer(Modifier.width(10.dp))
                        Text("New board", color = Color(0xFF17132B), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardStack(board: TierList) {
    Box(Modifier.size(142.dp, 100.dp)) {
        repeat(3) { i ->
            val c = board.rows.getOrNull(i)?.color ?: tierColors[i]
            Box(Modifier.padding(start = (i * 22).dp, top = (i * 5).dp).size(76.dp, 88.dp)
                .clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(c), Color(c).copy(alpha = .55f)))))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TierPreview(board: TierList, palette: Palette, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(palette.elevated.copy(alpha = .6f))
        .clickable { onClick() }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        board.rows.forEach { row ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(Color(row.color).copy(alpha = .12f)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Color(row.color)), contentAlignment = Alignment.Center) {
                    Text(row.name, color = Color(0xFF18131E), fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.items.take(7).forEach { item ->
                        if (item.startsWith("content://") || item.startsWith("file://")) AsyncImage(item, null, Modifier.size(43.dp).clip(RoundedCornerShape(11.dp)))
                        else Box(Modifier.size(43.dp).clip(RoundedCornerShape(11.dp)).background(palette.elevated))
                    }
                }
                if (row.items.size > 7) Text("+" + (row.items.size - 7), color = palette.muted, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorScreen(
    board: TierList, palette: Palette, showTitles: Boolean, dragged: String?,
    rowBounds: MutableMap<Int, Rect>, itemBounds: MutableMap<Pair<Int, Int>, Rect>,
    onBack: () -> Unit, onAddImages: () -> Unit, onAddTier: () -> Unit,
    onEditTier: (Int, TierRow) -> Unit, onDrop: (String, Float, Float) -> Unit,
    onDragStart: (String) -> Unit, onDragCancel: () -> Unit, onExport: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(48.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleAction(palette, onBack) { Icon(Icons.Outlined.ArrowBack, null, tint = palette.text) }
                Spacer(Modifier.weight(1f))
                Surface(onClick = onExport, shape = RoundedCornerShape(30.dp), color = palette.surface, border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Share, null, tint = palette.text)
                        Spacer(Modifier.width(8.dp))
                        Text("Share", color = palette.text, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(48.dp))
            Text(board.title, color = palette.text, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
            Text(board.rows.sumOf { it.items.size }.toString() + " items · " + board.rows.size + " tiers", color = palette.muted, fontSize = 16.sp)
            Spacer(Modifier.height(32.dp))
            board.rows.forEachIndexed { ri, row ->
                Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    .onGloballyPositioned { c -> val p = c.positionInRoot(); rowBounds[ri] = Rect(p.x, p.y, p.x + c.size.width, p.y + c.size.height) }
                    .clip(RoundedCornerShape(26.dp)).background(Color(row.color).copy(alpha = .12f))
                    .border(if (dragged != null) 1.5.dp else 0.dp, if (dragged != null) Color(row.color) else Color.Transparent, RoundedCornerShape(26.dp))
                    .padding(10.dp).animateContentSize(spring())) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.width(88.dp).heightIn(min = 104.dp).clip(RoundedCornerShape(21.dp)).background(Color(row.color)), contentAlignment = Alignment.Center) {
                            Text(row.name, color = Color(0xFF17131D), fontSize = 28.sp, fontWeight = FontWeight.Black, maxLines = 2)
                        }
                        Column(Modifier.weight(1f)) {
                            if (row.items.isEmpty()) Box(Modifier.fillMaxWidth().height(104.dp), contentAlignment = Alignment.CenterStart) {
                                Text("Drop items here", color = palette.muted, fontSize = 13.sp)
                            } else FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                row.items.forEachIndexed { ii, item ->
                                    Box(Modifier.onGloballyPositioned { c -> val p = c.positionInRoot(); itemBounds[ri to ii] = Rect(p.x, p.y, p.x + c.size.width, p.y + c.size.height) }) {
                                        if (item.startsWith("content://") || item.startsWith("file://")) DraggableImage(item, palette, showTitles, { onDragStart(item) }, { x, y -> onDrop(item, x, y) }, onDragCancel)
                                        else Surface(shape = RoundedCornerShape(12.dp), color = palette.elevated) { Text(item, Modifier.padding(12.dp), color = palette.text) }
                                    }
                                }
                            }
                        }
                        IconButton(onClick = { onEditTier(ri, row) }) { Icon(Icons.Outlined.MoreHoriz, "Edit tier", tint = palette.muted) }
                    }
                }
            }
            if (board.images.isNotEmpty()) {
                Text("UNPLACED ITEMS · " + board.images.size, color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Surface(shape = RoundedCornerShape(22.dp), color = palette.surface) {
                    FlowRow(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        board.images.forEach { uri -> DraggableImage(uri, palette, showTitles, { onDragStart(uri) }, { x, y -> onDrop(uri, x, y) }, onDragCancel) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp), shape = RoundedCornerShape(42.dp), color = palette.surface, border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(onClick = onAddTier, modifier = Modifier.weight(.85f).height(78.dp), shape = RoundedCornerShape(36.dp), color = palette.elevated) {
                    Box(contentAlignment = Alignment.Center) { Text("Edit tiers", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                }
                Surface(onClick = onAddImages, modifier = Modifier.weight(1.35f).height(78.dp), shape = RoundedCornerShape(36.dp), color = palette.accent) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Outlined.Add, null, tint = Color(0xFF17132B))
                        Spacer(Modifier.width(6.dp))
                        Text("Add items", color = Color(0xFF17132B), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableImage(uri: String, palette: Palette, showTitle: Boolean, onStart: () -> Unit, onFinish: (Float, Float) -> Unit, onCancel: () -> Unit) {
    var dragging by remember(uri) { mutableStateOf(false) }
    var origin by remember(uri) { mutableStateOf(Offset.Zero) }
    var last by remember(uri) { mutableStateOf(Offset.Zero) }
    val currentOrigin by rememberUpdatedState(origin)
    val scale by animateFloatAsState(if (dragging) 1.1f else 1f, animationSpec = spring(dampingRatio = .55f), label = "dragScale")
    Column(Modifier.scale(scale).width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(uri, "Tier item", Modifier.size(86.dp).clip(RoundedCornerShape(15.dp))
            .border(1.dp, palette.border, RoundedCornerShape(15.dp))
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(uri) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset -> dragging = true; last = currentOrigin + offset; onStart() },
                    onDragEnd = { dragging = false; onFinish(last.x, last.y) },
                    onDragCancel = { dragging = false; onCancel() },
                    onDrag = { change, _ -> last = currentOrigin + change.position; change.consume() }
                )
            })
        if (showTitle) Text(uri.substringAfterLast('/').take(12), color = palette.muted, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun CircleAction(palette: Palette, onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.size(62.dp), shape = CircleShape, color = palette.surface, border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun SettingsScreen(
    palette: Palette, theme: Int, language: String, showTitles: Boolean, haptics: Boolean, quality: String,
    onBack: () -> Unit, onTheme: (Int) -> Unit, onLanguage: (String) -> Unit,
    onShowTitles: (Boolean) -> Unit, onHaptics: (Boolean) -> Unit, onQuality: (String) -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(48.dp))
        CircleAction(palette, onBack) { Icon(Icons.Outlined.ArrowBack, null, tint = palette.text) }
        Spacer(Modifier.height(46.dp))
        Text("Settings", color = palette.text, fontSize = 35.sp, fontWeight = FontWeight.Black)
        Text("Tierly", color = palette.muted, fontSize = 16.sp)
        Spacer(Modifier.height(28.dp))
        SettingsGroup("Appearance", palette) {
            SettingValue("Theme", if (theme == 0) "Classic" else "Dark", palette) { onTheme(1 - theme) }
            SettingValue("Language", language, palette) { onLanguage(if (language == "English") "Русский" else "English") }
            SettingSwitch("Show item titles", showTitles, palette, onShowTitles)
            SettingSwitch("Haptics", haptics, palette, onHaptics)
        }
        SettingsGroup("Data", palette) {
            SettingValue("Back up boards", "›", palette) { Toast.makeText(context, "Backup will be added in a later test build", Toast.LENGTH_SHORT).show() }
            SettingValue("Restore backup", "›", palette) { Toast.makeText(context, "Restore will be added in a later test build", Toast.LENGTH_SHORT).show() }
            SettingValue("Export quality", quality, palette) { onQuality(if (quality == "High") "Standard" else "High") }
        }
        SettingsGroup("About", palette) {
            SettingValue("Send feedback", "›", palette) { Toast.makeText(context, "Feedback option will be added later", Toast.LENGTH_SHORT).show() }
            SettingValue("Privacy policy", "›", palette) { Toast.makeText(context, "Boards are stored locally on this device.", Toast.LENGTH_SHORT).show() }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun SettingsGroup(title: String, palette: Palette, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
        Text(title, color = palette.muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, bottom = 10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(28.dp)).padding(horizontal = 18.dp, vertical = 8.dp), content = content)
    }
}

@Composable
private fun SettingValue(title: String, value: String, palette: Palette, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(72.dp).clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = palette.text, fontSize = 17.sp)
        Text(value, color = palette.muted, fontSize = 16.sp)
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, palette: Palette, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = palette.text, fontSize = 17.sp)
        Switch(checked, onChange)
    }
}

private fun insertionIndexForDrop(centers: List<Pair<Float, Float>>, x: Float, y: Float): Int {
    if (centers.isEmpty()) return 0
    val nearest = centers.indices.minByOrNull { i ->
        val dx = centers[i].first - x
        val dy = centers[i].second - y
        dx * dx + dy * dy
    } ?: return 0
    return if (x >= centers[nearest].first) nearest + 1 else nearest
}

private fun exportTierList(context: Context, board: TierList, quality: String) {
    runCatching {
        val width = 1080
        val pad = 44f
        val tile = 112f
        val gap = 12f
        val columns = 7
        val heights = board.rows.map { maxOf(132f, ((it.items.size + columns - 1) / columns).coerceAtLeast(1) * (tile + gap) + 16f) }
        val height = (220f + heights.sum() + 18f * (board.rows.size - 1) + 50f).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = NativeCanvas(bitmap)
        canvas.drawColor(android.graphics.Color.rgb(13, 12, 19))
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; textSize = 58f; typeface = Typeface.create("sans-serif", Typeface.BOLD) }
        canvas.drawText(board.title, pad, 105f, text)
        text.color = android.graphics.Color.LTGRAY
        text.textSize = 30f
        text.typeface = Typeface.DEFAULT
        canvas.drawText(board.rows.sumOf { it.items.size }.toString() + " items · " + board.rows.size + " tiers", pad, 158f, text)
        var top = 205f
        board.rows.forEachIndexed { ri, row ->
            val rowHeight = heights[ri]
            val argb = row.color.toInt()
            val color = android.graphics.Color.argb(255, android.graphics.Color.red(argb), android.graphics.Color.green(argb), android.graphics.Color.blue(argb))
            val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.argb(35, android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color)) }
            canvas.drawRoundRect(RectF(pad, top, width - pad, top + rowHeight), 28f, 28f, band)
            val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            canvas.drawRoundRect(RectF(pad + 12, top + 12, pad + 116, top + rowHeight - 12), 22f, 22f, label)
            val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.rgb(25, 20, 30); textSize = 42f; typeface = Typeface.create("sans-serif-black", Typeface.BOLD); textAlign = Paint.Align.CENTER }
            canvas.drawText(row.name, pad + 64, top + rowHeight / 2 + 14, labelText)
            row.items.forEachIndexed { ii, uriText ->
                val left = pad + 142 + (ii % columns) * (tile + gap)
                val itemTop = top + 14 + (ii / columns) * (tile + gap)
                val uri = runCatching { Uri.parse(uriText) }.getOrNull()
                val image = if (uri != null && (uriText.startsWith("content://") || uriText.startsWith("file://"))) runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull() else null
                if (image != null) {
                    val src = if (image.width > image.height) {
                        val crop = (image.width - image.height) / 2
                        android.graphics.Rect(crop, 0, crop + image.height, image.height)
                    } else {
                        val crop = (image.height - image.width) / 2
                        android.graphics.Rect(0, crop, image.width, crop + image.width)
                    }
                    canvas.drawBitmap(image, src, RectF(left, itemTop, left + tile, itemTop + tile), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    image.recycle()
                }
            }
            top += rowHeight + 18f
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "TIERLY_" + board.title.replace(Regex("[^A-Za-z0-9_-]"), "_") + "_" + System.currentTimeMillis() + ".png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/TIERLY")
        }
        val resolver = context.contentResolver
        val outputUri = if (Build.VERSION.SDK_INT >= 29) resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            else resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        val saved = outputUri ?: error("Could not create image file")
        resolver.openOutputStream(saved)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, if (quality == "High") 100 else 88, it) }
            ?: error("Could not write image")
        bitmap.recycle()
        Toast.makeText(context, "Image saved to Pictures/TIERLY", Toast.LENGTH_LONG).show()
    }.onFailure { Toast.makeText(context, "Export failed: " + (it.message ?: "unknown error"), Toast.LENGTH_LONG).show() }
}
