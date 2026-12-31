package app.tierly

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt


@Composable
fun BoardCard(b: Board, i: Int, max: Int, toggle: () -> Unit, open: (Float) -> Unit, menu: () -> Unit) {
    var centre by remember { mutableStateOf(0f) }
    val info: @Composable (@Composable () -> Unit) -> Unit = { lead ->
        Row(Modifier.padding(8.dp, 6.dp, 4.dp, 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            lead()
            Column(Modifier.weight(1f).press { open(centre) }) {
                Txt(b.name, 19, 800)
                Txt(meta(b), 12, color = LocalSkin.current.mut)
            }
            Pill(Modifier.size(48.dp), onClick = menu) { DotsIcon() }
        }
    }
    Box(Modifier.fillMaxWidth().onGloballyPositioned { centre = it.boundsInRoot().center.y; cardRects[b.id] = it.boundsInRoot() }.rise(i + 2).glass(40).tap(toggle).padding(12.dp)) {
        AnimatedContent(b.closed, transitionSpec = {
            (fadeIn(tween(420, 90)) + scaleIn(tween(420, 90), .96f)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) { _, _ -> spring(.88f, 160f) }
        }, label = "card") { closed ->
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (!closed) {
                    b.tiers.forEachIndexed { n, t ->
                        val mine = b.items.filter { it.tier == n }
                        Row(Modifier.fillMaxWidth().glass(24, Color(t.color)).padding(5.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                            Tag(t, Modifier.size(40.dp))
                            mine.take(max).forEach { Thumb(it.path, 30, 38) }
                            if (mine.size > max) Txt("+${mine.size - max}", 13, color = LocalSkin.current.mut)
                        }
                    }
                    info {}
                } else {
                    info {
                        Box(Modifier.size(62.dp, 60.dp)) {
                            repeat(3) { n ->
                                val m = Modifier.offset((n * 13).dp, if (n == 1) 4.dp else 8.dp).graphicsLayer { rotationZ = n * 10f - 10f }
                                val item = b.items.getOrNull(n)
                                if (item != null) Thumb(item.path, 36, 48, m, 10)
                                else Box(m.size(36.dp, 48.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF655B9B)))
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(8.dp).height(6.dp), Arrangement.spacedBy(3.dp)) {
                        b.tiers.forEachIndexed { n, t ->
                            val count = b.items.count { it.tier == n }
                            Box(Modifier.weight(if (count == 0) .3f else count.toFloat()).fillMaxHeight().clip(CircleShape).background(Color(t.color)))
                        }
                    }
                }
            }
        }
    }
}
