package app.tierly

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.io.File

/** The same picture in two boards: same id (shared boards keep it), same name, or the same file. */
fun matches(a: Board, b: Board): List<Pair<Item, Item>> = a.items.mapNotNull { x ->
    val y = b.items.find { it.id == x.id }
        ?: b.items.find { x.name.isNotEmpty() && it.name.equals(x.name, true) }
        ?: b.items.find { File(it.path).length() == File(x.path).length() && File(it.path).readBytes().contentEquals(File(x.path).readBytes()) }
    y?.let { x to it }
}

@Composable
fun CompareSheet(a: Board, b: Board, close: () -> Unit) {
    val pairs = matches(a, b).filter { it.first.tier >= 0 && it.second.tier >= 0 }
    val differ = pairs.filter { it.first.tier != it.second.tier }.sortedByDescending { kotlin.math.abs(it.first.tier - it.second.tier) }
    Sheet(tr("Comparison", "Сравнение"), close, cancel = false) {
        if (pairs.isEmpty()) Txt(tr("No common ranked pictures", "Нет общих расставленных картинок"))
        else Txt(tr("Agreement: ", "Совпадение: ") + (pairs.size - differ.size) * 100 / pairs.size + "% · " + (pairs.size - differ.size) + "/" + pairs.size, 18, 800)
        differ.take(40).forEach { (x, y) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Thumb(x.path, 36, 48)
                a.tiers.getOrNull(x.tier)?.let { Tag(it, Modifier.size(40.dp)) }
                Txt("→", 18, color = LocalSkin.current.mut)
                b.tiers.getOrNull(y.tier)?.let { Tag(it, Modifier.size(40.dp)) }
                Txt(x.name, 12, lines = 2, modifier = Modifier.weight(1f))
            }
        }
    }
}
