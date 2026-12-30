package app.tierly

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Tier(val name: String, val color: Long)
data class Item(val id: String, val name: String, val tier: Int, val path: String, val note: String = "")
data class Board(val id: String, val name: String, val tiers: List<Tier>, val items: List<Item> = emptyList(),
    val closed: Boolean = false, val date: Long = System.currentTimeMillis(), val pinned: Boolean = false)

val PAL = listOf(0xFFFF6B5A, 0xFFFF5D9E, 0xFFFFA53D, 0xFFF5D547, 0xFFB5D94C, 0xFF72C96A, 0xFF35C9B0, 0xFF55A8FF, 0xFF6C7BFF, 0xFFA08FFF, 0xFFD17CF0, 0xFF9A98AB)
val BASE = listOf(PAL[0], PAL[2], PAL[3], PAL[5], PAL[7])
fun uid() = UUID.randomUUID().toString().replace("-", "").take(12)
fun caption(n: String) = n.isNotEmpty() && !n.matches(Regex("[\\d\\s_().-]+"))
fun ink(c: Long): Long = if ((c shr 16 and 255) * .299 + (c shr 8 and 255) * .587 + (c and 255) * .114 > 130) 0xFF15131C else 0xFFFFFFFF

// The backup format is the same as in the web version, so boards can be moved over.
private fun toJson(list: List<Board>, embed: Boolean) = JSONArray(list.map { b ->
    JSONObject().put("id", b.id).put("name", b.name).put("closed", b.closed).put("pinned", b.pinned).put("date", b.date)
        .put("tiers", JSONArray(b.tiers.map { it.name }))
        .put("colors", JSONArray(b.tiers.map { "#%06x".format(it.color and 0xFFFFFF) }))
        .put("items", JSONArray(b.items.map { i ->
            val o = JSONObject().put("id", i.id).put("name", i.name).put("tier", i.tier).put("note", i.note)
            if (embed) o.put("src", "data:image/jpeg;base64," + Base64.encodeToString(File(i.path).readBytes(), Base64.NO_WRAP))
            else o.put("path", i.path)
        }))
})

private fun fromJson(c: Context, a: JSONArray) = List(a.length()) { n ->
    val b = a.getJSONObject(n)
    val t = b.getJSONArray("tiers")
    val colors = b.optJSONArray("colors")
    val items = b.getJSONArray("items")
    Board(b.getString("id"), b.getString("name"),
        List(t.length()) { k ->
            val hex = colors?.optString(k).orEmpty()
            Tier(t.getString(k), if (hex.length == 7) Color.parseColor(hex).toLong() and 0xFFFFFFFF else BASE[k % 5])
        },
        List(items.length()) { k ->
            val i = items.getJSONObject(k)
            val path = i.optString("path").ifEmpty {
                val f = File(c.filesDir, "${uid()}.img")
                f.writeBytes(Base64.decode(i.getString("src").substringAfter(','), Base64.DEFAULT))
                f.path
            }
            Item(i.getString("id"), i.optString("name"), i.getInt("tier"), path, i.optString("note"))
        }, b.optBoolean("closed"), b.optLong("date", System.currentTimeMillis()), b.optBoolean("pinned"))
}

fun load(c: Context): List<Board> = runCatching { fromJson(c, JSONArray(File(c.filesDir, "boards3.json").readText())) }.getOrDefault(emptyList())
fun save(c: Context, l: List<Board>) = File(c.filesDir, "boards3.json").writeText(toJson(l, false).toString())
fun backup(c: Context, uri: Uri, l: List<Board>): Boolean = runCatching {
    c.contentResolver.openOutputStream(uri)!!.use { it.write(JSONObject().put("boards", toJson(l, true)).toString().toByteArray()) }
}.isSuccess
fun restore(c: Context, uri: Uri): List<Board>? = runCatching {
    val text = c.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    val boards = JSONObject(text).getJSONArray("boards")
    // A file from someone else must never point at paths on this phone: only embedded pictures count.
    for (n in 0 until boards.length()) {
        val items = boards.getJSONObject(n).getJSONArray("items")
        for (k in 0 until items.length()) items.getJSONObject(k).remove("path")
    }
    fromJson(c, boards)
}.getOrNull()

fun importImage(c: Context, u: Uri): Item? = runCatching {
    val bm = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, info, _ ->
        val k = minOf(1f, 640f / maxOf(info.size.width, info.size.height))
        d.setTargetSize(maxOf(1, (info.size.width * k).toInt()), maxOf(1, (info.size.height * k).toInt()))
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val f = File(c.filesDir, "${uid()}.img")
    f.outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    var name = ""
    c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) name = it.getString(0).orEmpty().substringBeforeLast('.')
    }
    Item(uid(), name, -1, f.path)
}.getOrNull()

fun drawBoard(c: Context, b: Board, style: Int, meta: String, wide: Boolean, quality: Float, labels: Boolean): Bitmap {
    val dark = style == 1
    val rows = b.tiers.indices.map { t -> b.items.filter { it.tier == t } }
    val longest = rows.maxOfOrNull { it.size } ?: 0
    val per = if (wide) maxOf(7, longest) else 7
    val w = if (wide) maxOf(1000f, 205f + per * 113) else 1000f
    val lines = rows.map { maxOf(1, (it.size + per - 1) / per) }
    val head = if (labels) 170f else 24f
    val h = head + 30f + lines.sumOf { it * 139 + 28 }
    val q = minOf(quality, 8000f / w, 8000f / h)
    val out = Bitmap.createBitmap((w * q).toInt(), (h * q).toInt(), Bitmap.Config.ARGB_8888)
    val x = Canvas(out)
    x.scale(q, q)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    x.drawColor(if (dark) 0xFF090812.toInt() else 0xFFF1F0F8.toInt())
    listOf(Triple(150f, 60f, 0xA08FFF), Triple(w - 100f, h * .3f, 0xFF5D9E), Triple(200f, h * .75f, 0x35C9B0), Triple(w - 150f, h, 0x55A8FF)).forEach { (cx, cy, col) ->
        p.shader = RadialGradient(cx, cy, 520f, col or 0x55000000, col, Shader.TileMode.CLAMP)
        x.drawRect(0f, 0f, w, h, p)
    }
    p.shader = null
    p.typeface = c.resources.getFont(R.font.jakarta)
    fun text(s: String, tx: Float, ty: Float, size: Float, color: Int, weight: Int = 800, max: Float = w - 70f, center: Boolean = false) {
        p.color = color
        p.textSize = size
        p.setFontVariationSettings("'wght' $weight")
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        val width = p.measureText(s)
        p.textScaleX = if (width > max) max / width else 1f
        x.drawText(s, tx, ty, p)
        p.textScaleX = 1f
    }
    if (labels) {
        text(b.name, 36f, 88f, 56f, if (dark) 0xFFF4F3FA.toInt() else 0xFF17151F.toInt())
        text(meta, 36f, 134f, 28f, if (dark) 0xFFAAA8BD.toInt() else 0xFF5D5A70.toInt(), 500)
    }
    var y = head
    rows.forEachIndexed { t, items ->
        val tier = b.tiers[t]
        val col = tier.color.toInt()
        val rh = lines[t] * 139f + 14
        val r = RectF(24f, y, w - 24f, y + rh)
        p.color = if (dark) 0x1C968CC8 else 0x99FFFFFF.toInt()
        x.drawRoundRect(r, 48f, 48f, p)
        p.color = -1
        p.shader = LinearGradient(24f, y, w - 24f, y + rh, col and 0xFFFFFF or 0x45000000, col and 0xFFFFFF or 0x18000000, Shader.TileMode.CLAMP)
        x.drawRoundRect(r, 48f, 48f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = if (dark) 0x30CDC4FF else -1
        x.drawRoundRect(r, 48f, 48f, p)
        p.style = Paint.Style.FILL
        p.color = col
        p.setShadowLayer(24f, 0f, 0f, col and 0xFFFFFF or 0x88000000.toInt())
        x.drawRoundRect(RectF(36f, y + 12, 152f, y + rh - 12), 36f, 36f, p)
        p.clearShadowLayer()
        text(tier.name, 94f, y + rh / 2 + 14, 40f, ink(tier.color).toInt(), max = 100f, center = true)
        items.forEachIndexed item@{ n, item ->
            val bm = BitmapFactory.decodeFile(item.path) ?: return@item
            val left = 170f + n % per * 113
            val top = y + 14 + n / per * 139
            val dst = RectF(left, top, left + 96, top + 125)
            val k = maxOf(96f / bm.width, 125f / bm.height)
            val sw = 96f / k
            val sh = 125f / k
            x.save()
            x.clipPath(Path().apply { addRoundRect(dst, 26f, 26f, Path.Direction.CW) })
            p.color = -1
            x.drawBitmap(bm, Rect(((bm.width - sw) / 2).toInt(), ((bm.height - sh) / 2).toInt(), ((bm.width + sw) / 2).toInt(), ((bm.height + sh) / 2).toInt()), dst, p)
            if (labels && caption(item.name)) {
                p.color = 0xAA000000.toInt()
                x.drawRect(left, dst.bottom - 24, dst.right, dst.bottom, p)
                text(item.name, left + 6, dst.bottom - 7, 16f, -1, 500, 84f)
            }
            x.restore()
        }
        y += rh + 14
    }
    return out
}

fun savePicture(c: Context, out: Bitmap, jpeg: Boolean): Uri? {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "tierly_${System.currentTimeMillis()}." + if (jpeg) "jpg" else "png")
        put(MediaStore.Images.Media.MIME_TYPE, if (jpeg) "image/jpeg" else "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Tierly")
    }
    val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    c.contentResolver.openOutputStream(uri)?.use { out.compress(if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 92, it) }
    return uri
}

fun saveToDownloads(c: Context, name: String, list: List<Board>): Uri? = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, name)
        put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
        put(MediaStore.Downloads.RELATIVE_PATH, "Download/Tierly")
    }
    val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
    check(backup(c, uri, list))
    uri
}.getOrNull()

/** The five best pictures as a board of places 1 to 5, so the usual export can draw it. */
fun topFive(b: Board, title: String): Board {
    val best = b.items.filter { it.tier >= 0 }.sortedBy { it.tier }.take(5)
    if (best.isEmpty()) return b
    return b.copy(name = "$title · ${b.name}", tiers = best.mapIndexed { i, it -> Tier("${i + 1}", b.tiers[it.tier].color) },
        items = best.mapIndexed { i, it -> it.copy(tier = i) })
}

/** A poster with the winner, places 2 to 5 and the totals. */
fun drawYear(c: Context, b: Board, dark: Boolean, labels: Boolean, title: String, total: String): Bitmap {
    val out = Bitmap.createBitmap(1000, 1500, Bitmap.Config.ARGB_8888)
    val x = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    p.shader = LinearGradient(0f, 0f, 1000f, 1500f,
        if (dark) intArrayOf(0xFF4A34A8.toInt(), 0xFF15122A.toInt(), 0xFF5C2450.toInt()) else intArrayOf(0xFFDCD3FF.toInt(), 0xFFF6F4FF.toInt(), 0xFFFFD6E8.toInt()),
        null, Shader.TileMode.CLAMP)
    x.drawRect(0f, 0f, 1000f, 1500f, p)
    p.shader = null
    p.typeface = c.resources.getFont(R.font.jakarta)
    p.textAlign = Paint.Align.CENTER
    fun text(t: String, y: Float, size: Float) {
        p.color = if (dark) -1 else 0xFF17151F.toInt()
        p.textSize = size
        p.setFontVariationSettings("'wght' 800")
        p.textScaleX = minOf(1f, 920f / maxOf(1f, p.measureText(t)))
        x.drawText(t, 500f, y, p)
        p.textScaleX = 1f
    }
    fun picture(item: Item, r: RectF, radius: Float) {
        val bm = BitmapFactory.decodeFile(item.path) ?: return
        val k = maxOf(r.width() / bm.width, r.height() / bm.height)
        val shader = BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply {
            setScale(k, k)
            postTranslate(r.centerX() - bm.width * k / 2, r.centerY() - bm.height * k / 2)
        })
        p.color = -1
        p.shader = shader
        x.drawRoundRect(r, radius, radius, p)
        p.shader = null
    }
    val best = b.items.filter { it.tier >= 0 }.sortedBy { it.tier }.take(5)
    if (labels) {
        text(title, 130f, 76f)
        text(b.name, 200f, 40f)
    }
    best.firstOrNull()?.let {
        picture(it, RectF(250f, 250f, 750f, 915f), 56f)
        if (labels && caption(it.name)) text("1. " + it.name, 985f, 44f)
    }
    best.drop(1).forEachIndexed { i, item ->
        val left = 62f + i * 224
        picture(item, RectF(left, 1035f, left + 204, 1307f), 32f)
    }
    if (labels) text(total, 1420f, 36f)
    return out
}
