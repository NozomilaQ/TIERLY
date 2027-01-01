package app.tierly

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.json.JSONObject

/** The newest release on GitHub: its version and the APK address. */
fun latestRelease(): Pair<String, String>? = runCatching {
    val o = JSONObject(String(bytes("https://api.github.com/repos/NozomilaQ/TIERLY/releases/latest", mapOf("Accept" to "application/vnd.github+json"))))
    val assets = o.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it).getString("browser_download_url") }.first { it.endsWith(".apk") }
    o.getString("tag_name").removePrefix("v") to apk
}.getOrNull()

fun newer(there: String, here: String): Boolean {
    val a = there.split('.').map { it.toIntOrNull() ?: 0 }
    val b = here.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

@Composable
fun VideoSheet(close: () -> Unit, start: (Int, Uri?) -> Unit) {
    var speed by remember { mutableStateOf(1) }
    var music by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { music = it }
    Sheet(tr("Video", "Видео"), close, ok = tr("Make", "Создать"), onOk = { start(listOf(45, 30, 18)[speed], music) }) {
        Choice(listOf(tr("Slow", "Медленно"), tr("Normal", "Обычно"), tr("Fast", "Быстро")), speed) { speed = it }
        Pill(Modifier.fillMaxWidth(), onClick = { picker.launch(arrayOf("audio/mp4", "audio/aac", "audio/x-m4a")) }) {
            Txt(if (music == null) tr("Add music (m4a)", "Добавить музыку (m4a)") else tr("Music chosen", "Музыка выбрана"), 14, 800)
        }
    }
}

/** Drag boards by the handle to set their order on the home screen. */
@Composable
fun ReorderSheet(boards: List<Board>, close: () -> Unit, save: (List<Board>) -> Unit) {
    var list by remember { mutableStateOf(boards) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableStateOf(0f) }
    var height by remember { mutableStateOf(1) }
    val gap = with(LocalDensity.current) { 12.dp.toPx() }
    Sheet(tr("Board order", "Порядок досок"), close, onOk = { save(list) }) {
        list.forEach { b ->
            key(b.id) {
                Row(Modifier.fillMaxWidth().zIndex(if (dragged == b.id) 1f else 0f).graphicsLayer { translationY = if (dragged == b.id) shift else 0f }
                    .onSizeChanged { height = it.height }.glass(22).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).pointerInput(b.id) {
                        detectDragGestures(onDragStart = { dragged = b.id; shift = 0f; buzz(1) }, onDragEnd = { dragged = null }, onDragCancel = { dragged = null }) { change, d ->
                            change.consume()
                            shift += d.y
                            val at = list.indexOfFirst { it.id == b.id }
                            val to = if (shift > 0) at + 1 else at - 1
                            val step = height + gap
                            if (to in list.indices && kotlin.math.abs(shift) > step / 2) {
                                list = list.toMutableList().also { java.util.Collections.swap(it, at, to) }
                                shift -= if (shift > 0) step else -step
                                buzz(0)
                            }
                        }
                    }, Alignment.Center) { Icon("M5 8h14M5 12h14M5 16h14", 2f, Accent, 22) }
                    Txt(b.name, 15, 800, lines = 1)
                }
            }
        }
    }
}
