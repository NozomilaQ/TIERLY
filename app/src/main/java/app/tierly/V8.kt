package app.tierly

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.media.*
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

// Picture shape of a board: upright, square, wide.
val SHAPES = listOf(46 to 60, 54 to 54, 76 to 50)
val RATIOS = listOf(.75f, 1f, 1.5f)
val ACCENTS = listOf(0xFFA08FFF, 0xFF55A8FF, 0xFF35C9B0, 0xFFFF7FB4, 0xFFFFA53D)

fun sound() = runCatching {
    val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 45)
    tone.startTone(ToneGenerator.TONE_PROP_ACK, 160)
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 400)
}

fun templates(c: Context): List<Pair<String, List<Tier>>> = runCatching {
    val a = JSONArray(c.getSharedPreferences("s", 0).getString("templates", "[]"))
    List(a.length()) { n ->
        val o = a.getJSONObject(n)
        val t = o.getJSONArray("t")
        o.getString("n") to List(t.length()) { Tier(t.getJSONObject(it).getString("n"), t.getJSONObject(it).getLong("c")) }
    }
}.getOrDefault(emptyList())

fun saveTemplate(c: Context, b: Board) {
    val all = templates(c).filter { it.first != b.name } + (b.name to b.tiers)
    val json = JSONArray(all.takeLast(8).map { (name, tiers) ->
        JSONObject().put("n", name).put("t", JSONArray(tiers.map { JSONObject().put("n", it.name).put("c", it.color) }))
    })
    c.getSharedPreferences("s", 0).edit().putString("templates", json.toString()).apply()
}

@Composable
private fun Screen(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(LocalSkin.current.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Haze()
        Page {
            Pill(Modifier.size(48.dp), onClick = close) { BackIcon() }
            Txt(title, 28, 800, modifier = Modifier.padding(8.dp))
            body()
        }
    }
}

/** Knockout: winners meet again until one is left. */
@Composable
fun Tournament(b: Board, close: () -> Unit, share: (Board) -> Unit) {
    var queue by remember { mutableStateOf(b.items.shuffled()) }
    var next by remember { mutableStateOf(listOf<Item>()) }
    var out by remember { mutableStateOf(listOf<Item>()) }
    fun pick(win: Item, lose: Item) {
        var rest = queue.drop(2)
        var winners = next + win
        out = listOf(lose) + out
        // An odd one goes through to the next round.
        if (rest.size < 2) {
            rest = winners + rest
            winners = emptyList()
        }
        queue = rest
        next = winners
    }
    val over = queue.size + next.size < 2
    Screen(if (over) tr("Winner", "Победитель") else tr("Tournament · left ", "Турнир · осталось ") + (queue.size + next.size), close) {
        if (over) {
            val best = (queue + next + out).take(5)
            best.firstOrNull()?.let {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { Thumb(it.path, 240, 320, r = 30) }
                Txt(it.name, 22, 800)
            }
            Pill(Modifier.fillMaxWidth(), main = true, onClick = {
                share(b.copy(tiers = best.mapIndexed { i, _ -> Tier("${i + 1}", PAL[(i * 2) % PAL.size]) }, items = best.mapIndexed { i, it -> it.copy(tier = i) }))
            }) { Txt(tr("Share", "Поделиться"), 15, 800, OnAccent) }
        } else BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = ((maxWidth.value - 12) / 2).toInt()
            val first = queue[0]
            val second = queue[1]
            key(first.id, second.id) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Thumb(first.path, width, width * 4 / 3, Modifier.press { pick(first, second) }, 24)
                    Thumb(second.path, width, width * 4 / 3, Modifier.press { pick(second, first) }, 24)
                }
            }
        }
    }
}

/** Pictures come one at a time and stay where they are put. The result is a new board. */
@Composable
fun Blind(b: Board, close: () -> Unit, duo: Boolean = false, save: (Board) -> Unit) {
    val order = remember { b.items.shuffled() }
    var placed by remember { mutableStateOf(listOf<Item>()) }
    val item = order.getOrNull(placed.size)
    Screen(tr("Blind ranking", "Вслепую") + " · ${placed.size}/${order.size}", close) {
        if (item != null) Box(Modifier.fillMaxWidth(), Alignment.Center) { key(item.id) { Thumb(item.path, 210, 280, r = 28) } }
        b.tiers.forEachIndexed { n, t ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Pill(Modifier.size(52.dp), onClick = { if (item != null) placed = placed + item.copy(tier = n) }) { Txt(t.name, 18, 800, Color(t.color)) }
                placed.filter { it.tier == n }.takeLast(6).forEach { Thumb(it.path, 36, 48) }
            }
        }
        if (item == null && duo) {
            val mine = b.items.associate { it.id to it.tier }
            val both = placed.filter { (mine[it.id] ?: -1) >= 0 }
            val same = both.count { mine[it.id] == it.tier }
            Txt(if (both.isEmpty()) tr("Nothing to compare", "Нечего сравнивать") else tr("Agreement: ", "Совпадение: ") + same * 100 / both.size + "%", 24, 800, Accent)
            both.filter { mine[it.id] != it.tier }.forEach { x ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Thumb(x.path, 40, 54)
                    b.tiers.getOrNull(mine[x.id] ?: -1)?.let { Tag(it, Modifier.size(40.dp)) }
                    Txt("→", 18)
                    b.tiers.getOrNull(x.tier)?.let { Tag(it, Modifier.size(40.dp)) }
                }
            }
        }
        if (item == null && !duo) Pill(Modifier.fillMaxWidth(), main = true, onClick = {
            save(b.copy(id = uid(), name = b.name + tr(" (blind)", " (вслепую)"), pinned = false, items = placed.map { it.copy(id = uid()) }))
        }) { Txt(tr("Save as a new board", "Сохранить новой доской"), 15, 800, OnAccent) }
    }
}

@Composable
fun RandomSheet(b: Board, close: () -> Unit) {
    val wishes = b.items.filter { it.status == "wish" }
    var item by remember { mutableStateOf(wishes.randomOrNull()) }
    Sheet(if (b.kind == "films") tr("What to watch", "Что посмотреть") else tr("What to play", "Во что поиграть"), close, cancel = false) {
        val one = item
        if (one == null) Txt(tr("Mark pictures with “Wish” first.", "Сначала отметьте картинки статусом «Хочу»."))
        else {
            Box(Modifier.fillMaxWidth(), Alignment.Center) { key(one.id) { Thumb(one.path, 180, 240, r = 24) } }
            Txt(one.name, 18, 800)
            Pill(Modifier.fillMaxWidth(), onClick = { item = wishes.filter { it.id != one.id }.randomOrNull() ?: one }) { Txt(tr("Again", "Ещё раз"), 15, 800) }
        }
    }
}

/** 9:16 canvas with the picture in the middle, for stories. */
fun story(picture: Bitmap, dark: Boolean): Bitmap {
    val out = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val x = Canvas(out)
    x.drawColor(if (dark) 0xFF090812.toInt() else 0xFFF1F0F8.toInt())
    val k = minOf(1040f / picture.width, 1840f / picture.height)
    val w = picture.width * k
    val h = picture.height * k
    x.drawBitmap(picture, null, RectF(540 - w / 2, 960 - h / 2, 540 + w / 2, 960 + h / 2), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

/** A short video: ranked pictures appear one by one, from the lowest tier to the best. */
fun makeVideo(c: Context, b: Board, frames: Int = 30, music: Uri? = null): Uri? = runCatching {
    // Only AAC sound can be put into an MP4 without re-encoding.
    val sound = music?.let { MediaExtractor().apply { setDataSource(c, it, null) } }
    val soundFormat = sound?.let { x ->
        (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == "audio/mp4a-latm" }
            ?.let { x.selectTrack(it); x.getTrackFormat(it) }
    }
    var soundTrack = -1
    val items = b.items.filter { it.tier >= 0 }.sortedByDescending { it.tier }.takeLast(60)
    require(items.isNotEmpty())
    val file = java.io.File(c.cacheDir, "show.mp4")
    val format = MediaFormat.createVideoFormat("video/avc", 720, 1280).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, 5_000_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, 30)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val codec = MediaCodec.createEncoderByType("video/avc")
    codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val surface = codec.createInputSurface()
    codec.start()
    val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val info = MediaCodec.BufferInfo()
    var track = -1
    var written = 0
    fun drain(end: Boolean) {
        if (end) codec.signalEndOfInputStream()
        var idle = 0
        while (idle < 100) {
            val index = codec.dequeueOutputBuffer(info, 10_000)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                if (soundFormat != null) soundTrack = muxer.addTrack(soundFormat)
                muxer.start()
            } else if (index >= 0) {
                if (info.size > 0 && track >= 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    info.presentationTimeUs = written++ * 33_333L
                    muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
                }
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            } else {
                if (!end) return
                idle++
            }
        }
    }
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    p.textAlign = Paint.Align.CENTER
    p.typeface = c.resources.getFont(R.font.jakarta)
    p.setFontVariationSettings("'wght' 800")
    items.forEach { item ->
        val picture = BitmapFactory.decodeFile(item.path) ?: return@forEach
        val tier = b.tiers[item.tier]
        for (frame in 0 until frames) {
            val x = surface.lockHardwareCanvas()
            x.drawColor(0xFF0D0B16.toInt())
            val t = minOf(1f, frame / 10f)
            val grow = 1f - (1f - t) * (1f - t)
            val w = 480f * (.7f + .3f * grow)
            val h = w * picture.height / picture.width
            p.alpha = (255 * grow).toInt()
            x.drawBitmap(picture, null, RectF(360 - w / 2, 660 - h / 2, 360 + w / 2, 660 + h / 2), p)
            p.color = tier.color.toInt()
            p.textSize = 130f
            x.drawText(tier.name, 360f, 230f, p)
            p.color = -1
            p.textSize = 44f
            x.drawText(item.name, 360f, 1130f, p)
            surface.unlockCanvasAndPost(x)
            drain(false)
        }
    }
    drain(true)
    if (sound != null && soundTrack >= 0) {
        val buffer = java.nio.ByteBuffer.allocate(262144)
        val sample = MediaCodec.BufferInfo()
        while (sound.sampleTime >= 0 && sound.sampleTime < written * 33_333L) {
            val size = sound.readSampleData(buffer, 0)
            if (size < 0) break
            sample.set(0, size, sound.sampleTime, MediaCodec.BUFFER_FLAG_KEY_FRAME)
            muxer.writeSampleData(soundTrack, buffer, sample)
            sound.advance()
        }
    }
    sound?.release()
    codec.stop()
    codec.release()
    muxer.stop()
    muxer.release()
    surface.release()
    val uri = c.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "tierly_${System.currentTimeMillis()}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Tierly")
    })!!
    c.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
    file.delete()
    uri
}.getOrNull()
