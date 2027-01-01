package app.tierly

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Name, note, rating, status, finishing date and replacing the picture. */
@Composable
fun PictureSheet(start: Item, kind: String, close: () -> Unit, save: (Item) -> Unit, delete: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var item by remember { mutableStateOf(start) }
    var full by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val made = withContext(Dispatchers.IO) { importImage(c, uri) }
            if (made != null) item = item.copy(path = made.path)
        }
    }
    Sheet(tr("Picture", "Картинка"), close, onOk = { save(item) }) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Thumb(item.path, 150, 200, r = 22) }
        Pill(Modifier.fillMaxWidth(), onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Txt(tr("Replace picture", "Заменить картинку"), 14, 800)
        }
        Input(item.name, { item = item.copy(name = it.take(60)) }, tr("Name", "Название"))
        Input(item.note, { item = item.copy(note = it.take(2000)) }, tr("Note", "Заметка"), lines = 3)
        if (item.note.length > 80) Pill(Modifier.fillMaxWidth(), onClick = { full = true }) { Txt(tr("Read in full", "Раскрыть полностью"), 14) }
        if (full) NoteWindow(item.note) { full = false }
        if (kind != "other") {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            for (n in 1..5) Txt(if (n <= item.rating) "★" else "☆", 30, color = Color(0xFFFFC447),
                modifier = Modifier.press { item = item.copy(rating = if (item.rating == n) 0 else n) })
        }
        val states = listOf("", "done", "dropped", "wish")
        Choice(listOf("—", if (kind == "films") tr("Watched", "Смотрел") else tr("Done", "Прошёл"), tr("Dropped", "Бросил"), tr("Wish", "Хочу")), states.indexOf(item.status).coerceAtLeast(0)) {
            item = item.copy(status = states[it], done = if (states[it] == "done" && item.done == 0L) System.currentTimeMillis() else item.done)
        }
        if (item.status == "done") Pill(Modifier.fillMaxWidth(), onClick = {
            val day = Calendar.getInstance().apply { timeInMillis = item.done }
            DatePickerDialog(c, { _, y, m, d -> item = item.copy(done = Calendar.getInstance().apply { set(y, m, d) }.timeInMillis) },
                day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH)).show()
        }) { Txt((if (kind == "films") tr("Watched ", "Просмотрено ") else tr("Finished ", "Пройдено ")) + SimpleDateFormat("d MMM yyyy", if (ru) Locale("ru") else Locale.ENGLISH).format(item.done), 14) }
        }
        Pill(Modifier.fillMaxWidth(), onClick = { delete(); close() }) { Txt(tr("Delete", "Удалить"), 15, 800, Color(0xFFFF6B5A)) }
    }
}

/** Full screen: pictures appear one by one, from the lowest tier to the best. */
@Composable
fun Present(b: Board, close: () -> Unit) {
    val order = remember { b.items.filter { it.tier >= 0 }.sortedByDescending { it.tier } }
    var at by remember { mutableStateOf(0) }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(LocalSkin.current.bg).tap { if (at < order.size - 1) at++ else close() }, Alignment.Center) {
        AnimatedContent(order.getOrNull(at), transitionSpec = {
            (fadeIn(tween(500)) + scaleIn(spring(.65f, 160f), .6f)) togetherWith (fadeOut(tween(300)) + scaleOut(tween(300), 1.2f))
        }, label = "show") { item ->
            if (item == null) Txt(tr("Nothing ranked yet", "Пока ничего не расставлено"), 18)
            else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                b.tiers.getOrNull(item.tier)?.let { Tag(it, Modifier.size(84.dp)) }
                Thumb(item.path, 270, 360, r = 32)
                Txt(item.name, 22, 800)
            }
        }
    }
}

fun kinds() = listOf(tr("Games", "Игры"), tr("Films", "Фильмы"), tr("Off-topic", "Оффтоп"))
val KINDS = listOf("games", "films", "other")

@Composable
fun StatsSheet(b: Board, close: () -> Unit) {
    Sheet(tr("Statistics", "Статистика"), close, cancel = false) {
        Txt(plural(b.items.size, "item", "картинка", "картинки", "картинок"), 18, 800)
        val most = b.tiers.indices.maxOfOrNull { t -> b.items.count { it.tier == t } }?.coerceAtLeast(1) ?: 1
        b.tiers.forEachIndexed { n, t ->
            val count = b.items.count { it.tier == n }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tag(t, Modifier.size(32.dp))
                Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth(count.toFloat() / most).height(12.dp).background(Color(t.color))) }
                Txt("$count", 13, 800)
            }
        }
        if (b.kind != "other") {
            fun of(state: String) = b.items.count { it.status == state }
            Txt((if (b.kind == "films") tr("Watched", "Просмотрено") else tr("Done", "Пройдено")) + ": " + of("done"), 15)
            Txt(tr("Dropped", "Брошено") + ": " + of("dropped"), 15)
            Txt(tr("In plans", "В планах") + ": " + of("wish"), 15)
            val rated = b.items.filter { it.rating > 0 }
            if (rated.isNotEmpty()) Txt(tr("Average rating", "Средняя оценка") + ": " + "%.1f".format(rated.map { it.rating }.average()) + " ★", 15)
        }
    }
}
