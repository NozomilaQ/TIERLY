package app.tierly

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Categories of The Game Awards (2026).
val NOMINATIONS = listOf(
    "Game of the Year" to "Игра года", "Best Game Direction" to "Лучшая режиссура", "Best Narrative" to "Лучший сюжет",
    "Best Art Direction" to "Лучшее художественное оформление", "Best Score and Music" to "Лучшая музыка", "Best Audio Design" to "Лучший звук",
    "Best Performance" to "Лучшая актёрская игра", "Innovation in Accessibility" to "Доступность", "Games for Impact" to "Игры со смыслом",
    "Best Ongoing Game" to "Лучшая развивающаяся игра", "Best Community Support" to "Лучшая поддержка сообщества",
    "Best Independent Game" to "Лучшая инди-игра", "Best Debut Indie Game" to "Лучший инди-дебют", "Best Mobile Game" to "Лучшая мобильная игра",
    "Best VR/AR Game" to "Лучшая VR/AR-игра", "Best Action Game" to "Лучший экшен", "Best Action/Adventure Game" to "Лучший экшен-адвенчур",
    "Best RPG" to "Лучшая RPG", "Best Fighting Game" to "Лучший файтинг", "Best Family Game" to "Лучшая семейная игра",
    "Best Sim/Strategy Game" to "Лучший симулятор или стратегия", "Best Sports/Racing Game" to "Лучший спорт или гонки",
    "Best Multiplayer Game" to "Лучший мультиплеер", "Best Adaptation" to "Лучшая адаптация", "Most Anticipated Game" to "Самая ожидаемая",
    "Players' Voice" to "Выбор игроков", "Best Esports Game" to "Лучшая киберспортивная игра", "Best Esports Athlete" to "Лучший киберспортсмен",
    "Best Esports Team" to "Лучшая команда", "Content Creator of the Year" to "Контент-мейкер года")

fun kinds() = listOf(tr("Games", "Игры"), tr("Films", "Фильмы"), tr("Off-topic", "Оффтоп"))
val KINDS = listOf("games", "films", "other")

data class Pick(val items: List<String> = emptyList(), val winner: String = "")
data class AwardState(val sources: List<String> = emptyList(), val picks: Map<Int, Pick> = emptyMap())

private fun strings(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }

private fun loadAwards(c: Context): AwardState = runCatching {
    val o = JSONObject(File(c.filesDir, "awards.json").readText())
    val picks = o.getJSONObject("picks")
    AwardState(strings(o.optJSONArray("sources")), picks.keys().asSequence().associate { key ->
        val p = picks.getJSONObject(key)
        key.toInt() to Pick(strings(p.optJSONArray("items")), p.optString("winner"))
    })
}.getOrDefault(AwardState())

private fun saveAwards(c: Context, s: AwardState) {
    val picks = JSONObject()
    s.picks.forEach { (n, p) -> picks.put("$n", JSONObject().put("items", JSONArray(p.items)).put("winner", p.winner)) }
    File(c.filesDir, "awards.json").writeText(JSONObject().put("sources", JSONArray(s.sources)).put("picks", picks).toString())
}

private fun drawAwards(c: Context, winners: List<Pair<String, Item>>): Bitmap {
    val out = Bitmap.createBitmap(1080, 220 + winners.size * 220, Bitmap.Config.RGB_565)
    val x = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    x.drawColor(0xFF0D0B14.toInt())
    p.typeface = c.resources.getFont(R.font.jakarta)
    p.setFontVariationSettings("'wght' 800")
    fun text(t: String, tx: Float, ty: Float, size: Float, color: Int, max: Float) {
        p.color = color
        p.textSize = size
        p.textScaleX = minOf(1f, max / maxOf(1f, p.measureText(t)))
        x.drawText(t, tx, ty, p)
        p.textScaleX = 1f
    }
    text("YOUR GAME AWARDS", 50f, 130f, 72f, 0xFFFFC447.toInt(), 980f)
    winners.forEachIndexed { i, (title, item) ->
        val top = 200f + i * 220
        p.color = 0xFF1C1A28.toInt()
        x.drawRoundRect(RectF(30f, top, 1050f, top + 200), 36f, 36f, p)
        BitmapFactory.decodeFile(item.path)?.let { x.drawBitmap(it, null, RectF(50f, top + 15, 178f, top + 185), p) }
        text(title, 215f, top + 90, 40f, 0xFFFFC447.toInt(), 800f)
        text(item.name, 215f, top + 150, 36f, -1, 800f)
    }
    return out
}

@Composable
fun Awards(boards: List<Board>, ask: (@Composable () -> Unit) -> Unit, close: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(loadAwards(c)) }
    fun update(s: AwardState) {
        state = s
        saveAwards(c, s)
    }
    val used = boards.filter { it.id in state.sources }
    val pool = used.flatMap { it.items }.distinctBy { it.id }
    fun sources() = ask {
        var chosen by remember { mutableStateOf(state.sources.toSet()) }
        Sheet(tr("Where to take games from", "Откуда брать игры"), close, onOk = { update(state.copy(sources = chosen.toList())) }) {
            boards.forEach { b ->
                Pill(Modifier.fillMaxWidth(), main = b.id in chosen, onClick = { chosen = if (b.id in chosen) chosen - b.id else chosen + b.id }) {
                    Txt(b.name + " · " + b.items.size, 14, 800, if (b.id in chosen) OnAccent else LocalSkin.current.fg, Modifier.padding(8.dp))
                }
            }
        }
    }
    fun nominate(n: Int, title: String) = ask {
        var chosen by remember { mutableStateOf(state.picks[n]?.items.orEmpty()) }
        Sheet(title, close, onOk = {
            val old = state.picks[n] ?: Pick()
            update(state.copy(picks = state.picks + (n to Pick(chosen, old.winner.takeIf { it in chosen } ?: chosen.singleOrNull().orEmpty()))))
        }) {
            Txt(tr("Up to 6 nominees", "До 6 номинантов") + " · ${chosen.size}", 12, color = LocalSkin.current.mut)
            pool.chunked(4).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { item ->
                        val on = item.id in chosen
                        Thumb(item.path, 58, 76, Modifier.press { if (on) chosen = chosen - item.id else if (chosen.size < 6) chosen = chosen + item.id }
                            .border(if (on) 3.dp else 0.dp, if (on) Accent else Color.Transparent, RoundedCornerShape(13.dp)))
                    }
                }
            }
        }
    }
    fun share() {
        val winners = NOMINATIONS.mapIndexedNotNull { n, name ->
            pool.find { it.id == state.picks[n]?.winner }?.let { tr(name.first, name.second) to it }
        }
        if (winners.isEmpty()) return
        scope.launch {
            val uri: Uri = withContext(Dispatchers.IO) { runCatching { savePicture(c, drawAwards(c, winners), false) }.getOrNull() } ?: return@launch
            val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = ClipData.newRawUri("", uri)
            c.startActivity(Intent.createChooser(intent, null))
        }
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        if (pool.isEmpty()) {
            Txt(tr("Choose tier lists with your games.", "Выберите тир-листы с вашими играми."), 15, modifier = Modifier.padding(8.dp))
            Pill(Modifier.fillMaxWidth(), main = true, onClick = { sources() }) { Txt(tr("Choose tier lists", "Выбрать тир-листы"), 15, 800, OnAccent) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(Modifier.weight(1f), onClick = { sources() }) { Txt(tr("Tier lists", "Тир-листы"), 14, 800) }
                Pill(Modifier.weight(1f), main = true, onClick = { share() }) { Txt(tr("Share", "Поделиться"), 14, 800, OnAccent) }
            }
            NOMINATIONS.forEachIndexed { n, name ->
                val title = tr(name.first, name.second)
                val pick = state.picks[n] ?: Pick()
                val nominees = pick.items.mapNotNull { id -> pool.find { it.id == id } }
                Column(Modifier.fillMaxWidth().glass(28).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                    Txt(title, 16, 800)
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        nominees.forEach { item ->
                            val won = item.id == pick.winner
                            Thumb(item.path, if (won) 66 else 50, if (won) 88 else 66, Modifier
                                .press { update(state.copy(picks = state.picks + (n to pick.copy(winner = item.id)))) }
                                .border(if (won) 3.dp else 0.dp, if (won) Color(0xFFFFC447) else Color.Transparent, RoundedCornerShape(13.dp)))
                        }
                        Pill(Modifier.size(48.dp), onClick = { nominate(n, title) }) { Txt("+", 22, 800) }
                    }
                    if (nominees.size > 1 && pick.winner.isEmpty()) Txt(tr("Tap the winner", "Нажмите на победителя"), 12, color = LocalSkin.current.mut)
                }
            }
        }
    }
}
