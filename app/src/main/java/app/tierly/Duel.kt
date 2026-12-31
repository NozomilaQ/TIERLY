package app.tierly

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Places unranked pictures one by one by comparing them with pictures already in tiers. */
@Composable
fun Duel(b: Board, change: (Board) -> Unit, back: () -> Unit) {
    val fresh = b.items.firstOrNull { it.tier < 0 }
    val filled = b.tiers.indices.filter { t -> b.items.any { it.tier == t } }
    var low by remember(fresh?.id) { mutableStateOf(0) }
    var high by remember(fresh?.id) { mutableStateOf(filled.size - 1) }
    var sure by remember { mutableStateOf(false) }
    fun place(tier: Int) {
        val item = fresh ?: return
        change(b.copy(items = b.items - item + item.copy(tier = tier)))
    }
    Page {
        Pill(Modifier.size(48.dp), onClick = back) { BackIcon() }
        if (fresh == null) {
            Txt(tr("All placed!", "Всё расставлено!"), 30, 800, modifier = Modifier.padding(8.dp))
            Pill(Modifier.fillMaxWidth(), onClick = {
                if (!sure) sure = true else change(b.copy(items = b.items.map { it.copy(tier = -1) }))
            }) { Txt(if (sure) tr("Tap again: all leave their tiers", "Нажмите ещё раз: все уйдут из тиров") else tr("Rank everything again", "Расставить всё заново"), 14, 800) }
        } else {
            Txt(tr("Left: ", "Осталось: ") + b.items.count { it.tier < 0 }, 13, color = LocalSkin.current.mut, modifier = Modifier.padding(8.dp))
            val middle = if (filled.isEmpty()) 0 else ((low + high) / 2).coerceIn(0, filled.size - 1)
            val tier = filled.getOrNull(middle)
            val peers = b.items.filter { it.tier == tier }
            val rival = peers.getOrNull(peers.size / 2)
            Txt(if (rival == null) tr("Which tier is this?", "В какой тир эту?") else tr("Which is better? Tap it", "Что лучше? Нажмите"), 26, 800, modifier = Modifier.padding(8.dp))
            if (tier == null || rival == null) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { Thumb(fresh.path, 200, 266, r = 24) }
                b.tiers.forEachIndexed { n, t ->
                    Pill(Modifier.fillMaxWidth(), onClick = { place(n) }) { Txt(t.name, 18, 800, Color(t.color)) }
                }
            } else key(fresh.id, rival.id) {
                fun better() {
                    if (low >= middle) place(tier) else high = middle - 1
                }
                fun worse() {
                    if (middle >= high) place(filled.getOrNull(middle + 1) ?: minOf(tier + 1, b.tiers.size - 1)) else low = middle + 1
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val width = ((maxWidth.value - 12) / 2).toInt()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(fresh to tr("New", "Новая"), rival to tr("From tier ", "Из тира ") + b.tiers[tier].name).forEachIndexed { i, (item, label) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Thumb(item.path, width, width * 4 / 3, Modifier.press { if (i == 0) better() else worse() }, 24)
                                Txt(label, 14, 800)
                                if (item.name.isNotEmpty()) Txt(item.name, 12, color = LocalSkin.current.mut, lines = 1)
                            }
                        }
                    }
                }
                Pill(Modifier.fillMaxWidth(), onClick = { place(tier) }) { Txt(tr("Equal: same tier", "Равны: в тот же тир"), 15, 800) }
            }
            if (b.items.count { it.tier < 0 } > 1) Pill(Modifier.fillMaxWidth(), onClick = { change(b.copy(items = b.items - fresh + fresh)) }) { Txt(tr("Later", "Позже"), 14) }
        }
    }
}
