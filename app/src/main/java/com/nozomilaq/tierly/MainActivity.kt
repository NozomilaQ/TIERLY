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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
private const val SAMPLE_KEY = "sample_seeded"

private data class TierRow(val name: String, val color: Long, val items: List<String>)
private data class TierList(
    val id: String,
    val title: String,
    val images: List<String> = emptyList(),
    val rows: List<TierRow> = emptyList()
)

private data class Palette(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val border: Color,
    val gradient: List<Color>
)

private val classicPalette = Palette(
    Color(0xFFF3F5FA), Color.White, Color(0xFFE9ECF5), Color(0xFF171923),
    Color(0xFF858A9B), Color(0xFF536DFE), Color(0xFFE3E6EF),
    listOf(Color(0xFFF7F8FC), Color(0xFFEFF1F8))
)
private val darkPalette = Palette(
    Color(0xFF101116), Color(0xFF1B1D25), Color(0xFF252834), Color(0xFFF2F3F8),
    Color(0xFFA5A9B8), Color(0xFF818CF8), Color(0xFF343847),
    listOf(Color(0xFF101116), Color(0xFF171827))
)
private val neonPalette = Palette(
    Color(0xFF090713), Color(0xFF151126), Color(0xFF21183A), Color(0xFFF7F1FF),
    Color(0xFFB8AFCF), Color(0xFFB78CFF), Color(0xFF6946A8),
    listOf(Color(0xFF090713), Color(0xFF17102C), Color(0xFF101A35))
)

private val sampleRows = listOf(
    TierRow("S", 0xFFFF668A, listOf("Red Dead Redemption 2", "Yakuza 0", "The Witcher 3")),
    TierRow("A", 0xFFFFA45B, listOf("Resident Evil 4", "GTA V", "Marvel's Spider-Man")),
    TierRow("B", 0xFFFFD66E, listOf("Devil May Cry 5", "Cyberpunk 2077", "Hades")),
    TierRow("C", 0xFF70CDA2, listOf("Days Gone", "Far Cry 5")),
    TierRow("D", 0xFF73A9F5, listOf("Just Cause 4"))
)

private fun loadLists(context: Context): List<TierList> = runCatching {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(LISTS_KEY, "[]") ?: "[]"
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val images = item.optJSONArray("images") ?: JSONArray()
        val rowsJson = item.optJSONArray("rows") ?: JSONArray()
        val rows = (0 until rowsJson.length()).mapNotNull { rowIndex ->
            val row = rowsJson.optJSONObject(rowIndex) ?: return@mapNotNull null
            val entries = row.optJSONArray("items") ?: JSONArray()
            TierRow(
                row.optString("name"),
                row.optLong("color"),
                (0 until entries.length()).map { entries.optString(it) }
            )
        }
        TierList(
            item.optString("id"),
            item.optString("title"),
            (0 until images.length()).map { images.optString(it) },
            rows
        )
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
        array.put(JSONObject().put("id", list.id).put("title", list.title)
            .put("images", images).put("rows", rows))
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit().putString(LISTS_KEY, array.toString()).apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TierlyApp() }
    }
}

@Composable
private fun TierlyApp() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var themeMode by remember { mutableStateOf(preferences.getInt(THEME_KEY, 0)) }
    val lists = remember {
        mutableStateListOf<TierList>().apply {
            addAll(loadLists(context))
            if (!preferences.getBoolean(SAMPLE_KEY, false)) {
                if (none { it.title == "Мой игровой рейтинг" }) {
                    add(0, TierList(UUID.randomUUID().toString(), "Мой игровой рейтинг", rows = sampleRows))
                    saveLists(context, this)
                }
                preferences.edit().putBoolean(SAMPLE_KEY, true).apply()
            }
        }
    }
    var selectedTab by remember { mutableStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var openedListId by remember { mutableStateOf<String?>(null) }
    val openedList = lists.firstOrNull { it.id == openedListId }
    val palette = when (themeMode) { 1 -> darkPalette; 2 -> neonPalette; else -> classicPalette }
    val isDark = themeMode != 0
    val colorScheme = if (isDark) darkColorScheme(
        primary = palette.accent, background = palette.background, surface = palette.surface,
        onBackground = palette.text, onSurface = palette.text
    ) else lightColorScheme(
        primary = palette.accent, background = palette.background, surface = palette.surface,
        onBackground = palette.text, onSurface = palette.text
    )

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { selectedUris ->
        val index = lists.indexOfFirst { it.id == openedListId }
        if (index >= 0 && selectedUris.isNotEmpty()) {
            selectedUris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            lists[index] = lists[index].copy(
                images = (lists[index].images + selectedUris.map(Uri::toString)).distinct()
            )
            saveLists(context, lists)
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        if (showCreateDialog) {
            AlertDialog(
                onDismissRequest = { showCreateDialog = false },
                title = { Text("Новый тир-лист") },
                text = {
                    OutlinedTextField(
                        value = newTitle, onValueChange = { newTitle = it },
                        label = { Text("Название") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(enabled = newTitle.isNotBlank(), onClick = {
                        val created = TierList(UUID.randomUUID().toString(), newTitle.trim(),
                            rows = listOf(
                                TierRow("S", 0xFFFF668A, emptyList()),
                                TierRow("A", 0xFFFFA45B, emptyList()),
                                TierRow("B", 0xFFFFD66E, emptyList()),
                                TierRow("C", 0xFF70CDA2, emptyList()),
                                TierRow("D", 0xFF73A9F5, emptyList())
                            ))
                        lists.add(0, created)
                        saveLists(context, lists)
                        openedListId = created.id
                        newTitle = ""
                        showCreateDialog = false
                    }) { Text("Создать") }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateDialog = false; newTitle = "" }) { Text("Отмена") }
                },
                containerColor = palette.surface,
                titleContentColor = palette.text,
                textContentColor = palette.muted
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                if (openedList == null) {
                    NavigationBar(containerColor = palette.surface) {
                        NavigationBarItem(
                            selected = selectedTab == 0, onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Outlined.Collections, null) }, label = { Text("Библиотека") }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1, onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Outlined.Settings, null) }, label = { Text("Настройки") }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (openedList == null && selectedTab == 0) {
                    FloatingActionButton(
                        onClick = { showCreateDialog = true },
                        containerColor = palette.accent, contentColor = Color.White,
                        shape = RoundedCornerShape(20.dp)
                    ) { Icon(Icons.Outlined.Add, contentDescription = "Создать тир-лист") }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize()
                    .background(Brush.verticalGradient(palette.gradient))
                    .padding(padding).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(Modifier.height(22.dp))
                if (openedList != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { openedListId = null }) {
                            Icon(Icons.Outlined.ArrowBack, "Назад", tint = palette.text)
                        }
                        Text(openedList.title, color = palette.text, fontSize = 21.sp,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            lists.removeAll { it.id == openedList.id }
                            saveLists(context, lists)
                            openedListId = null
                        }) { Icon(Icons.Outlined.Delete, "Удалить", tint = palette.muted) }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (openedList.rows.isNotEmpty()) {
                        Text("МОЙ РЕЙТИНГ", color = palette.muted, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                        Spacer(Modifier.height(12.dp))
                        openedList.rows.forEach { row ->
                            TierRowCard(row, palette, themeMode == 2)
                            Spacer(Modifier.height(9.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Изображения", color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Image, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Добавить изображения")
                    }
                    Spacer(Modifier.height(14.dp))
                    if (openedList.images.isEmpty()) {
                        EmptyCard(palette, "Пока нет изображений",
                            "Добавь картинки из галереи — они сохранятся в этой подборке.")
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            openedList.images.forEach { imageUri ->
                                Box {
                                    AsyncImage(
                                        model = imageUri, contentDescription = "Изображение тир-листа",
                                        modifier = Modifier.size(112.dp).clip(RoundedCornerShape(18.dp))
                                    )
                                    IconButton(onClick = {
                                        val index = lists.indexOfFirst { it.id == openedList.id }
                                        if (index >= 0) {
                                            lists[index] = lists[index].copy(images = lists[index].images - imageUri)
                                            saveLists(context, lists)
                                        }
                                    }, modifier = Modifier.align(Alignment.TopEnd)) {
                                        Icon(Icons.Outlined.Delete, "Убрать изображение", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TierlyMark(modifier = Modifier.size(50.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("TIERLY", color = palette.text, fontSize = 30.sp,
                                fontWeight = FontWeight.Black, letterSpacing = (-1.2).sp)
                            Text(if (selectedTab == 0) "Собери свой рейтинг" else "Настрой приложение",
                                color = palette.muted, fontSize = 14.sp)
                        }
                        if (selectedTab == 0) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(18.dp))
                                    .background(palette.elevated.copy(alpha = 0.82f))
                                    .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                                    .padding(horizontal = 13.dp, vertical = 10.dp)
                            ) { Text("✦", color = palette.accent, fontSize = 19.sp) }
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    if (selectedTab == 0) {
                        Text("Мои тир-листы", color = palette.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(7.dp))
                        Text("Все подборки — в одном месте.", color = palette.muted, fontSize = 14.sp)
                        Spacer(Modifier.height(18.dp))
                        lists.forEach { list ->
                            Card(
                                onClick = { openedListId = list.id },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                                    .border(1.dp, palette.border, RoundedCornerShape(22.dp)),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.surface)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(15.dp)) {
                                    if (list.rows.isNotEmpty()) {
                                        TierBoardPreview(list.rows, palette)
                                        Spacer(Modifier.height(15.dp))
                                    } else if (list.images.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            list.images.take(6).forEach { imageUri ->
                                                AsyncImage(
                                                    model = imageUri, contentDescription = null,
                                                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                            if (list.images.size > 6) {
                                                Text("+${list.images.size - 6}", color = palette.muted,
                                                    modifier = Modifier.padding(top = 12.dp), fontSize = 12.sp)
                                            }
                                        }
                                        Spacer(Modifier.height(13.dp))
                                    } else {
                                        EmptyBoardPreview(palette)
                                        Spacer(Modifier.height(13.dp))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(list.title, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                            Text(
                                                if (list.rows.isNotEmpty()) "${list.rows.sumOf { it.items.size }} позиций · ${list.rows.size} рангов"
                                                else "${list.images.size} изображений",
                                                color = palette.muted, fontSize = 13.sp
                                            )
                                        }
                                        Text("•••", color = palette.muted, fontSize = 19.sp,
                                            modifier = Modifier.padding(horizontal = 3.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Text("Внешний вид", color = palette.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Выбери оформление TIERLY", color = palette.muted, fontSize = 14.sp)
                        Spacer(Modifier.height(18.dp))
                        ThemeChoice("Classic", "Светлая минималистичная тема", 0, themeMode, palette) {
                            themeMode = 0
                            preferences.edit().putInt(THEME_KEY, 0).apply()
                        }
                        ThemeChoice("Dark", "Спокойная тёмная тема", 1, themeMode, palette) {
                            themeMode = 1
                            preferences.edit().putInt(THEME_KEY, 1).apply()
                        }
                        ThemeChoice("Neon Glass", "Стекло, неон и сияние как у иконки", 2, themeMode, palette) {
                            themeMode = 2
                            preferences.edit().putInt(THEME_KEY, 2).apply()
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("Тема применяется ко всему приложению и сохраняется автоматически.",
                            color = palette.muted, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun TierRowCard(row: TierRow, palette: Palette, neon: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface.copy(alpha = if (neon) 0.94f else 1f))
            .border(1.dp, if (neon) Color(row.color).copy(alpha = 0.52f) else palette.border,
                RoundedCornerShape(16.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier.size(width = 48.dp, height = 54.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(row.color)),
            contentAlignment = Alignment.Center
        ) {
            Text(row.name, color = Color(0xFF17121F), fontSize = 22.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(9.dp))
        if (row.items.isEmpty()) {
            Text("Перетащи сюда элементы", color = palette.muted, fontSize = 12.sp,
                modifier = Modifier.padding(top = 17.dp))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                row.items.forEach { item ->
                    Surface(
                        color = if (neon) palette.elevated else palette.background,
                        shape = RoundedCornerShape(9.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, if (neon) Color(row.color).copy(alpha = 0.28f) else palette.border
                        )
                    ) {
                        Text(item, color = palette.text, fontSize = 12.sp,
                            fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeChoice(
    title: String, subtitle: String, mode: Int, selected: Int, palette: Palette, onClick: () -> Unit
) {
    val active = mode == selected
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .border(if (active) 1.5.dp else 1.dp,
                if (active) palette.accent else palette.border, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface)
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(
                    when (mode) {
                        0 -> Brush.linearGradient(listOf(Color(0xFFF3F5FA), Color(0xFFBFC8E8)))
                        1 -> Brush.linearGradient(listOf(Color(0xFF101116), Color(0xFF41465D)))
                        else -> Brush.linearGradient(listOf(Color(0xFF110A24), Color(0xFF8655E8), Color(0xFF347DFF)))
                    }
                )
            )
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = palette.text, fontWeight = FontWeight.Bold)
                Text(subtitle, color = palette.muted, fontSize = 12.sp)
            }
            if (active) Text("✓", color = palette.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EmptyCard(palette: Palette, title: String, description: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = palette.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)
    ) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(17.dp))
                    .background(palette.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.Collections, null, tint = palette.accent) }
            Text(title, color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(description, color = palette.muted, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun TierlyMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF201A34), Color(0xFF111827))))
            .border(1.dp, Color(0xFF8C72D9).copy(alpha = 0.48f), RoundedCornerShape(16.dp))
            .padding(horizontal = 7.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(
                Color(0xFFFF725E), Color(0xFFFFB84D), Color(0xFFE9D84D),
                Color(0xFF70CDA2), Color(0xFF61A9F2)
            ).forEachIndexed { index, color ->
                Box(
                    Modifier.fillMaxWidth(if (index % 2 == 0) 0.92f else 0.78f)
                        .height(5.dp).clip(RoundedCornerShape(50)).background(color)
                )
            }
        }
    }
}

@Composable
private fun TierBoardPreview(rows: List<TierRow>, palette: Palette) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(palette.background.copy(alpha = 0.92f))
            .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(17.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        rows.take(5).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(row.color).copy(alpha = if (palette.background == Color(0xFFF3F5FA)) 0.17f else 0.13f))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(width = 31.dp, height = 26.dp)
                        .clip(RoundedCornerShape(7.dp)).background(Color(row.color)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(row.name, color = Color(0xFF17121F), fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(6.dp))
                val visible = row.items.take(7)
                visible.forEach { item ->
                    Box(
                        Modifier.padding(end = 4.dp).size(width = 28.dp, height = 26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.elevated)
                            .border(0.5.dp, palette.border, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(item.take(1).uppercase(), color = palette.muted,
                            fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (row.items.size > visible.size) {
                    Text("+${row.items.size - visible.size}", color = palette.muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyBoardPreview(palette: Palette) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(palette.background.copy(alpha = 0.75f))
            .border(1.dp, palette.border, RoundedCornerShape(17.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        listOf(
            Color(0xFFFF725E), Color(0xFFFFB84D), Color(0xFFE9D84D),
            Color(0xFF70CDA2), Color(0xFF61A9F2)
        ).forEachIndexed { index, color ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(color.copy(alpha = 0.14f)).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(width = 30.dp, height = 23.dp).clip(RoundedCornerShape(6.dp)).background(color))
                Spacer(Modifier.width(7.dp))
                repeat((4 - index.coerceAtMost(2))) {
                    Box(Modifier.padding(end = 4.dp).size(23.dp).clip(RoundedCornerShape(6.dp))
                        .background(palette.elevated))
                }
            }
        }
    }
}
