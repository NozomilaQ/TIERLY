package app.tierly

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Places every unranked picture by asking which of two is better. */
@Composable
fun Duel(b: Board, change: (Board) -> Unit, back: () -> Unit) {
    val fresh = b.items.firstOrNull { it.tier < 0 }
    val filled = b.tiers.indices.filter { t -> b.items.any { it.tier == t } }
    var low by remember(fresh?.id) { mutableStateOf(0) }
    var high by remember(fresh?.id) { mutableStateOf(filled.size - 1) }
    fun place(item: Item, tier: Int) = change(b.copy(items = b.items - item + item.copy(tier = tier)))
    fun finish(item: Item, at: Int) = place(item, filled.getOrNull(at) ?: minOf(filled.last() + 1, b.tiers.size - 1))
    LaunchedEffect(fresh?.id, filled.size) {
        if (fresh != null && filled.isEmpty()) place(fresh, b.tiers.size / 2)
    }
    Page {
        Pill(Modifier.size(48.dp), onClick = back) { BackIcon() }
        Txt(if (fresh == null) tr("All placed!", "Всё расставлено!") else tr("Which is better?", "Что лучше?"), 32, 800, modifier = Modifier.padding(8.dp))
        if (fresh != null && filled.isNotEmpty()) {
            val middle = ((low + high) / 2).coerceIn(0, filled.size - 1)
            val rival = b.items.first { it.tier == filled[middle] }
            Txt(tr("Left to place: ", "Осталось: ") + b.items.count { it.tier < 0 }, 13, color = LocalSkin.current.mut, modifier = Modifier.padding(horizontal = 8.dp))
            AnimatedContent(fresh to rival, transitionSpec = {
                (fadeIn(tween(420)) + scaleIn(spring(.8f, 160f), .9f)) togetherWith fadeOut(tween(220))
            }, label = "pair") { (left, right) ->
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val width = ((maxWidth.value - 12) / 2).toInt()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Thumb(left.path, width, width * 4 / 3, Modifier.press {
                            if (low >= middle) finish(left, middle) else high = middle - 1
                        }, 24)
                        Thumb(right.path, width, width * 4 / 3, Modifier.press {
                            if (middle >= high) finish(left, middle + 1) else low = middle + 1
                        }, 24)
                    }
                }
            }
            Pill(Modifier.fillMaxWidth(), onClick = { place(fresh, filled[middle]) }) { Txt(tr("They are equal", "Они равны"), 16, 800) }
        }
    }
}
