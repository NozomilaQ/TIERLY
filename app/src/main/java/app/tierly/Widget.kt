package app.tierly

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.RemoteViews

/** Home screen widget: the five best pictures of the pinned (or first) board. */
class TopWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = updateWidget(context)
}

fun updateWidget(c: Context) {
    val manager = AppWidgetManager.getInstance(c)
    val ids = manager.getAppWidgetIds(ComponentName(c, TopWidget::class.java))
    if (ids.isEmpty()) return
    val boards = load(c)
    val board = boards.firstOrNull { it.pinned } ?: boards.firstOrNull()
    val best = board?.items.orEmpty().filter { it.tier >= 0 }.sortedBy { it.tier }.take(5)
    val views = RemoteViews(c.packageName, R.layout.widget)
    views.setTextViewText(R.id.title, board?.name ?: "TIERLY")
    intArrayOf(R.id.p1, R.id.p2, R.id.p3, R.id.p4, R.id.p5).forEachIndexed { i, cell ->
        val picture = best.getOrNull(i)?.let { BitmapFactory.decodeFile(it.path) }
        if (picture == null) views.setImageViewResource(cell, 0)
        else views.setImageViewBitmap(cell, Bitmap.createScaledBitmap(picture, 120, 160, true))
    }
    views.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
    manager.updateAppWidget(ids, views)
}
