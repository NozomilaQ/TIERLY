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
data class Item(val id: String, val name: String, val tier: Int, val path: String)
data class Board(val id: String, val name: String, val tiers: List<Tier>, val items: List<Item> = emptyList(),
    val closed: Boolean = false, val date: Long = System.currentTimeMillis())

val PAL = listOf(0xFFFF6B5A, 0xFFFF5D9E, 0xFFFFA53D, 0xFFF5D547, 0xFFB5D94C, 0xFF72C96A, 0xFF35C9B0, 0xFF55A8FF, 0xFF6C7BFF, 0xFFA08FFF, 0xFFD17CF0, 0xFF9A98AB)
val BASE = listOf(PAL[0], PAL[2], PAL[3], PAL[5], PAL[7])
fun uid() = UUID.randomUUID().toString().replace("-", "").take(12)
fun caption(n: String) = n.isNotEmpty() && !n.matches(Regex("[\\d\\s_().-]+"))
fun ink(c: Long): Long = if ((c shr 16 and 255) * .299 + (c shr 8 and 255) * .587 + (c and 255) * .114 > 130) 0xFF15131C else 0xFFFFFFFF

// The backup format is the same as in the web version, so boards can be moved over.
private fun toJson(list: List<Board>, embed: Boolean) = JSONArray(list.map { b ->
    JSONObject().put("id", b.id).put("name", b.name).put("closed", b.closed).put("date", b.date)
        .put("tiers", JSONArray(b.tiers.map { it.name }))
        .put("colors", JSONArray(b.tiers.map { "#%06x".format(it.color and 0xFFFFFF) }))
        .put("items", JSONArray(b.items.map { i ->
            val o = JSONObject().put("id", i.id).put("name", i.name).put("tier", i.tier)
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
            Item(i.getString("id"), i.optString("name"), i.getInt("tier"), path)
        }, b.optBoolean("closed"), b.optLong("date", System.currentTimeMillis()))
}

fun load(c: Context): List<Board> = runCatching { fromJson(c, JSONArray(File(c.filesDir, "boards3.json").readText())) }.getOrDefault(emptyList())
fun save(c: Context, l: List<Board>) = File(c.filesDir, "boards3.json").writeText(toJson(l, false).toString())
fun backup(c: Context, uri: Uri, l: List<Board>): Boolean = runCatching {
    c.contentResolver.openOutputStream(uri)!!.use { it.write(JSONObject().put("boards", toJson(l, true)).toString().toByteArray()) }
}.isSuccess
fun restore(c: Context, uri: Uri): List<Board>? = runCatching {
    val text = c.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    fromJson(c, JSONObject(text).getJSONArray("boards"))
}.getOrNull()

fun importImage(c: Context, u: Uri): Item? = runCatching {
    val bm = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, info, _ ->
        val k = minOf(1f, 320f / maxOf(info.size.width, info.size.height))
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
    val glass = style == 2
    val dark = style != 0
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
    // Liquid glass: a vivid backdrop, a blurred copy of it, and lenses on top.
    var liquid: Liquid? = null
    if (glass) {
        liquid = Liquid(x, w, h, q)
    }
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
        if (liquid != null) liquid.panel(r, 64f, col)
        else {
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
        }
        p.color = col
        p.setShadowLayer(24f, 0f, 0f, col and 0xFFFFFF or 0x88000000.toInt())
        x.drawRoundRect(RectF(36f, y + 12, 152f, y + rh - 12), 36f, 36f, p)
        p.clearShadowLayer()
        liquid?.gloss(RectF(36f, y + 12, 152f, y + rh - 12), 36f)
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
            liquid?.gloss(dst, 26f)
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

private class Liquid(val x: Canvas, val w: Float, val h: Float, q: Float) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sharp: Bitmap
    private val soft: Bitmap
    private val scale = minOf(q, .5f)

    init {
        sharp = Bitmap.createBitmap(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()), Bitmap.Config.ARGB_8888)
        val b = Canvas(sharp)
        b.scale(scale, scale)
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xFF1B0B4B.toInt(), 0xFF3B1470.toInt(), 0xFF06364D.toInt()), null, Shader.TileMode.CLAMP)
        b.drawRect(0f, 0f, w, h, p)
        // Bright drops of colour, so that the glass has something to bend.
        val colors = intArrayOf(0xFF5D9E, 0xA08FFF, 0x22D3EE, 0xFFC447, 0x35E0A1, 0x4F7BFF)
        val count = maxOf(9, (h / 130).toInt())
        for (n in 0 until count) {
            val cx = w * ((n * 0.618f) % 1f)
            val cy = h * ((n + .5f) / count)
            val radius = 150f + (n * 67) % 170
            val col = colors[n % colors.size]
            p.shader = RadialGradient(cx, cy, radius, intArrayOf(col or (0xF0 shl 24), col or (0xC0 shl 24), col), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
            b.drawCircle(cx, cy, radius, p)
        }
        var small = sharp
        repeat(4) { small = Bitmap.createScaledBitmap(small, maxOf(1, small.width / 2), maxOf(1, small.height / 2), true) }
        repeat(3) { small = Bitmap.createScaledBitmap(small, small.width * 2, small.height * 2, true) }
        soft = small
        p.shader = null
        p.color = -1
        x.drawBitmap(sharp, null, RectF(0f, 0f, w, h), p)
    }

    // The backdrop seen through glass: magnified around the middle of the shape.
    private fun lens(source: Bitmap, r: RectF, zoom: Float) = BitmapShader(source, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
        setLocalMatrix(Matrix().apply {
            setScale(w / source.width, h / source.height)
            postScale(zoom, zoom, r.centerX(), r.centerY())
        })
    }

    fun panel(r: RectF, radius: Float, tint: Int) {
        val shape = Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }
        p.shader = null
        p.color = 0xFF000000.toInt()
        p.setShadowLayer(34f, 0f, 16f, 0x80000000.toInt())
        x.drawPath(shape, p)
        p.clearShadowLayer()
        x.save()
        x.clipPath(shape)
        p.color = -1
        p.shader = lens(soft, r, 1.12f)
        x.drawRect(r, p)
        p.shader = null
        p.color = tint and 0xFFFFFF or 0x2E000000
        x.drawRect(r, p)
        // Refracting edge: a thick rim that shows the sharp backdrop much enlarged.
        p.style = Paint.Style.STROKE
        p.color = -1
        p.strokeWidth = 34f
        p.shader = lens(sharp, r, 1.35f)
        p.maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL)
        x.drawRoundRect(r, radius, radius, p)
        p.maskFilter = null
        p.style = Paint.Style.FILL
        x.restore()
        gloss(r, radius)
    }

    // Light on the surface: bright rim, inner reflection and a wet highlight.
    fun gloss(r: RectF, radius: Float) {
        p.style = Paint.Style.STROKE
        p.color = -1
        p.shader = LinearGradient(r.left, r.top, r.left + minOf(r.width(), 420f), r.bottom,
            intArrayOf(0xF2FFFFFF.toInt(), 0x26FFFFFF, 0x14FFFFFF, 0xB3FFFFFF.toInt()), floatArrayOf(0f, .3f, .7f, 1f), Shader.TileMode.MIRROR)
        p.strokeWidth = 3f
        x.drawRoundRect(r, radius, radius, p)
        p.strokeWidth = 6f
        p.maskFilter = BlurMaskFilter(5f, BlurMaskFilter.Blur.NORMAL)
        x.drawRoundRect(RectF(r).apply { inset(7f, 7f) }, radius - 7, radius - 7, p)
        p.maskFilter = null
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, r.top, 0f, r.top + r.height() * .45f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        val cap = RectF(r.left + radius * .45f, r.top + 5, r.right - radius * .45f, r.top + minOf(r.height() * .36f, 44f))
        x.drawRoundRect(cap, cap.height() / 2, cap.height() / 2, p)
        p.shader = null
    }
}
