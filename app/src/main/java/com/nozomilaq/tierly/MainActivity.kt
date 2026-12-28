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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Accent = Color(0xFF6875F5)
private val LightBackground = Color(0xFFF4F5FA)
private val DarkBackground = Color(0xFF101116)
private val LightSurface = Color.White
private val DarkSurface = Color(0xFF1B1D25)
private val LightText = Color(0xFF171923)
private val DarkText = Color(0xFFF2F3F8)
private val MutedLight = Color(0xFF858A9B)
private val MutedDark = Color(0xFFA5A9B8)
private const val PREFS = "tierly_preferences"
private const val LISTS_KEY = "tier_lists"
private const val DARK_KEY = "dark_theme"

private data class TierList(
    val id: String,
    val title: String,
    val images: List<String> = emptyList()
)

private fun loadLists(context: Context): List<TierList> {
    return runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LISTS_KEY, "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val imagesJson = item.optJSONArray("images") ?: JSONArray()
            TierList(
                id = item.optString("id"),
                title = item.optString("title"),
                images = (0 until imagesJson.length()).map { imagesJson.optString(it) }
            )
        }
    }.getOrDefault(emptyList())
}

private fun saveLists(context: Context, lists: List<TierList>) {
    val array = JSONArray()
    lists.forEach { list ->
        val images = JSONArray()
        list.images.forEach(images::put)
        array.put(JSONObject().put("id", list.id).put("title", list.title).put("images", images))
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
    var darkTheme by remember { mutableStateOf(preferences.getBoolean(DARK_KEY, false)) }
    val lists = remember { mutableStateListOf<TierList>().apply { addAll(loadLists(context)) } }
    var selectedTab by remember { mutableStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var openedListId by remember { mutableStateOf<String?>(null) }
    val openedList = lists.firstOrNull { it.id == openedListId }
    val background = if (darkTheme) DarkBackground else LightBackground
    val surface = if (darkTheme) DarkSurface else LightSurface
    val primaryText = if (darkTheme) DarkText else LightText
    val secondaryText = if (darkTheme) MutedDark else MutedLight
    val colors = if (darkTheme) darkColorScheme(
        primary = Accent,
        background = DarkBackground,
        surface = DarkSurface,
        onBackground = DarkText,
        onSurface = DarkText
    ) else lightColorScheme(
        primary = Accent,
        background = LightBackground,
        surface = LightSurface,
        onBackground = LightText,
        onSurface = LightText
    )

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { selectedUris ->
        val current = lists.indexOfFirst { it.id == openedListId }
        if (current >= 0 && selectedUris.isNotEmpty()) {
            selectedUris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            val updated = lists[current].copy(
                images = (lists[current].images + selectedUris.map(Uri::toString)).distinct()
            )
            lists[current] = updated
            saveLists(context, lists)
        }
    }

    MaterialTheme(colorScheme = colors) {
        if (showCreateDialog) {
            AlertDialog(
                onDismissRequest = { showCreateDialog = false },
                title = { Text("Новый тир-лист") },
                text = {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = newTitle.isNotBlank(),
                        onClick = {
                            val created = TierList(UUID.randomUUID().toString(), newTitle.trim())
                            lists.add(0, created)
                            saveLists(context, lists)
                            openedListId = created.id
                            newTitle = ""
                            showCreateDialog = false
                        }
                    ) { Text("Создать") }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateDialog = false; newTitle = "" }) {
                        Text("Отмена")
                    }
                }
            )
        }

        Scaffold(
            containerColor = background,
            bottomBar = {
                if (openedList == null) {
                    NavigationBar(containerColor = surface) {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Outlined.Collections, contentDescription = null) },
                            label = { Text("Библиотека") }
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                            label = { Text("Настройки") }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (openedList == null && selectedTab == 0) {
                    FloatingActionButton(
                        onClick = { showCreateDialog = true },
                        containerColor = Accent,
                        contentColor = Color.White,
                        shape = CircleShape
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Создать тир-лист")
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(background)
                    .padding(padding)
                    .padding(horizontal = 22.dp)
            ) {
                Spacer(Modifier.height(24.dp))
                if (openedList != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { openedListId = null }) {
                            Icon(Icons.Outlined.ArrowBack, contentDescription = "Назад", tint = primaryText)
                        }
                        Text(
                            openedList.title,
                            color = primaryText,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            lists.removeAll { it.id == openedList.id }
                            saveLists(context, lists)
                            openedListId = null
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Удалить тир-лист", tint = secondaryText)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text("Изображения", color = primaryText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Добавляй картинки из галереи — они сохранятся в этой подборке.", color = secondaryText)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Добавить изображения")
                    }
                    Spacer(Modifier.height(18.dp))
                    if (openedList.images.isEmpty()) {
                        EmptyCard(
                            surface = surface,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            title = "Пока нет изображений",
                            description = "Нажми «Добавить изображения», чтобы выбрать фотографии."
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            openedList.images.forEach { imageUri ->
                                Box {
                                    AsyncImage(
                                        model = imageUri,
                                        contentDescription = "Изображение тир-листа",
                                        modifier = Modifier.size(116.dp).clip(RoundedCornerShape(18.dp))
                                    )
                                    IconButton(
                                        onClick = {
                                            val index = lists.indexOfFirst { it.id == openedList.id }
                                            if (index >= 0) {
                                                lists[index] = lists[index].copy(images = lists[index].images - imageUri)
                                                saveLists(context, lists)
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Убрать изображение", tint = Color.White)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("TIERLY", color = primaryText, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.2).sp)
                            Text(
                                if (selectedTab == 0) "Твоя личная коллекция" else "Всё под контролем",
                                color = secondaryText,
                                fontSize = 14.sp
                            )
                        }
                        Box(
                            modifier = Modifier.size(42.dp).clip(CircleShape).background(surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("T", color = Accent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                    }
                    Spacer(Modifier.height(30.dp))
                    if (selectedTab == 0) {
                        Text("Мои тир-листы", color = primaryText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Твои подборки в одном месте.", color = secondaryText, fontSize = 14.sp)
                        Spacer(Modifier.height(22.dp))
                        if (lists.isEmpty()) {
                            EmptyCard(
                                surface = surface,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                title = "Пока здесь пусто",
                                description = "Нажми «+», создай тир-лист и добавь в него изображения."
                            )
                        } else {
                            lists.forEach { list ->
                                Card(
                                    onClick = { openedListId = list.id },
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = surface)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Accent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Outlined.Collections, contentDescription = null, tint = Accent)
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(list.title, color = primaryText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                            Text("${list.images.size} изображений", color = secondaryText, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text("Настройки", color = primaryText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(18.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = surface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Тёмная тема", color = primaryText, fontWeight = FontWeight.SemiBold)
                                    Text("Комфортное оформление для вечера", color = secondaryText, fontSize = 13.sp)
                                }
                                Switch(
                                    checked = darkTheme,
                                    onCheckedChange = {
                                        darkTheme = it
                                        preferences.edit().putBoolean(DARK_KEY, it).apply()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCard(
    surface: Color,
    primaryText: Color,
    secondaryText: Color,
    title: String,
    description: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = surface
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Collections, contentDescription = null, tint = Accent)
            }
            Text(title, color = primaryText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(description, color = secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}
