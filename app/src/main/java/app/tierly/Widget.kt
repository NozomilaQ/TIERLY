package app.tierly

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.widget.RemoteViews

private fun widgetPrefs(c: Context) = c.getSharedPreferences("widgets", 0)

/** Home screen widget: a podium of the five best pictures of a chosen board. */
class TopWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = updateWidget(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = updateWidget(context)
    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = widgetPrefs(context).edit()
        ids.forEach { edit.remove("$it") }
        edit.apply()
    }
}

fun updateWidget(c: Context) {
    val manager = AppWidgetManager.getInstance(c)
    val ids = manager.getAppWidgetIds(ComponentName(c, TopWidget::class.java))
    if (ids.isEmpty()) return
    val boards = load(c)
    ids.forEach { id ->
        val chosen = widgetPrefs(c).getString("$id", null)
        val board = boards.find { it.id == chosen } ?: boards.firstOrNull { it.pinned } ?: boards.firstOrNull()
        val options = manager.getAppWidgetOptions(id)
        val wide = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300).coerceAtLeast(180)
        val tall = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(100)
        // Drawn at the widget's own shape; capped so that it fits in a widget update.
        val scale = minOf(c.resources.displayMetrics.density, 900f / wide, 900f / tall)
        val views = RemoteViews(c.packageName, R.layout.widget)
        views.setImageViewBitmap(R.id.image, drawWidget(c, board, wide.toFloat(), tall.toFloat(), scale))
        val open = Intent(c, MainActivity::class.java).setAction("app.tierly.OPEN").putExtra("board", board?.id)
        views.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        manager.updateAppWidget(id, views)
    }
}

private fun drawWidget(c: Context, board: Board?, w: Float, h: Float, scale: Float): Bitmap {
    val out = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
    val x = Canvas(out)
    x.scale(scale, scale)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val frame = RectF(0f, 0f, w, h)
    x.clipPath(Path().apply { addRoundRect(frame, 26f, 26f, Path.Direction.CW) })
    p.shader = LinearGradient(0f, 0f, w, h, 0xF2241E42.toInt(), 0xF2121019.toInt(), Shader.TileMode.CLAMP)
    x.drawRect(frame, p)
    listOf(Triple(0f, 0f, c.getSharedPreferences("s", 0).getLong("accent", 0xFFA08FFF).toInt() and 0xFFFFFF), Triple(w, h * .3f, 0xFF5D9E), Triple(w * .4f, h, 0x35C9B0)).forEach { (cx, cy, colour) ->
        p.shader = RadialGradient(cx, cy, w * .55f, colour or 0x44000000, colour, Shader.TileMode.CLAMP)
        x.drawRect(frame, p)
    }
    p.shader = null
    p.style = Paint.Style.STROKE
    p.strokeWidth = 1.5f
    p.color = 0x40FFFFFF
    x.drawRoundRect(frame, 26f, 26f, p)
    p.style = Paint.Style.FILL
    p.typeface = c.resources.getFont(R.font.jakarta)
    p.setFontVariationSettings("'wght' 800")
    p.color = -1
    p.textSize = 14f
    val title = board?.name ?: "TIERLY"
    p.textScaleX = minOf(1f, (w - 28) / maxOf(1f, p.measureText(title)))
    x.drawText(title, 14f, 23f, p)
    p.textScaleX = 1f
    val best = board?.items.orEmpty().filter { it.tier >= 0 }.sortedBy { it.tier }.take(5)
    if (best.isEmpty()) {
        p.color = 0xFFAAA8BD.toInt()
        p.textSize = 12f
        x.drawText("Расставьте картинки по тирам", 14f, h / 2 + 12, p)
        return out
    }
    val pad = 12f
    val gap = 7f
    val top = 33f
    val area = h - top - pad
    val bigW = minOf(area * .75f, (w - pad * 2 - gap) * .38f)
    val bigH = bigW * 4 / 3
    val room = w - pad * 2 - gap - bigW
    // Four others in one row or in two rows, whichever makes them larger.
    val row = minOf((room - 3 * gap) / 4, area * .75f)
    val grid = minOf((room - gap) / 2, (area - gap) / 2 * .75f)
    val columns = if (row >= grid) 4 else 2
    val sw = maxOf(row, grid)
    val sh = sw * 4 / 3
    val rows = 4 / columns
    val used = bigW + gap + columns * sw + (columns - 1) * gap
    val left = (w - used) / 2
    val base = top + (area + bigH) / 2
    val places = mutableListOf(RectF(left, base - bigH, left + bigW, base))
    val block = rows * sh + (rows - 1) * gap
    val start = if (columns == 4) base - block else top + (area - block) / 2
    for (n in 0 until 4) {
        val sx = left + bigW + gap + (n % columns) * (sw + gap)
        val sy = start + (n / columns) * (sh + gap)
        places.add(RectF(sx, sy, sx + sw, sy + sh))
    }
    val medals = longArrayOf(0xFFFFC83D, 0xFFC9D1DE, 0xFFE59A5B, 0xFFA08FFF, 0xFFA08FFF)
    best.forEachIndexed { i, item ->
        val bm = BitmapFactory.decodeFile(item.path) ?: return@forEachIndexed
        val r = places[i]
        val radius = if (i == 0) 14f else 10f
        if (i == 0) {
            p.color = medals[0].toInt()
            p.setShadowLayer(12f, 0f, 0f, 0xAAFFC83D.toInt())
            x.drawRoundRect(RectF(r).apply { inset(-2.5f, -2.5f) }, radius + 2.5f, radius + 2.5f, p)
            p.clearShadowLayer()
        }
        val k = maxOf(r.width() / bm.width, r.height() / bm.height)
        p.shader = BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(r.centerX() - bm.width * k / 2, r.centerY() - bm.height * k / 2) })
        }
        p.color = -1
        x.drawRoundRect(r, radius, radius, p)
        p.shader = null
        val badge = if (i == 0) 10f else 8f
        p.color = medals[i].toInt()
        x.drawCircle(r.left + badge + 3, r.bottom - badge - 3, badge, p)
        p.color = 0xFF15131C.toInt()
        p.textSize = badge * 1.2f
        p.textAlign = Paint.Align.CENTER
        x.drawText("${i + 1}", r.left + badge + 3, r.bottom - badge - 3 + badge * .43f, p)
        p.textAlign = Paint.Align.LEFT
    }
    return out
}

/** Asks which board a new widget should show. */
class WidgetSetup : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val boards = load(this)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || boards.isEmpty()) {
            setResult(RESULT_OK, result)
            finish()
            return
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("TIERLY")
            .setItems(boards.map { it.name }.toTypedArray()) { _, which ->
                widgetPrefs(this).edit().putString("$id", boards[which].id).apply()
                updateWidget(this)
                setResult(RESULT_OK, result)
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }
}
