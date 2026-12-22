package app.calm.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Picture
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews

class CalmWidgetHost(ctx: Context, private val onGone: (Int) -> Unit) : AppWidgetHost(ctx.applicationContext, 1) {
    override fun onCreateView(ctx: Context, id: Int, info: AppWidgetProviderInfo?) = CalmWidgetView(ctx)
    override fun onAppWidgetRemoved(id: Int) = onGone(id)
}

/** Another app's widget, drawn without colour. Everything else about it is left alone. */
class CalmWidgetView(ctx: Context) : AppWidgetHostView(ctx) {
    var item = Item(-1)
        set(v) { field = v; judge() }
    private val judgeNow = Runnable { judge() }
    private val tellSize = Runnable { sendSize() }
    private var sent: Pair<Int, Int>? = null

    override fun setAppWidget(id: Int, info: AppWidgetProviderInfo?) {
        super.setAppWidget(id, info)
        setPadding(0, 0, 0, 0)
    }

    override fun updateAppWidget(views: RemoteViews?) {
        super.updateAppWidget(views)
        // Lists fill in a little after the first draw.
        postDelayed(judgeNow, 200)
        postDelayed(judgeNow, 1500)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        removeCallbacks(tellSize)
        postDelayed(tellSize, 150)
        postDelayed(judgeNow, 300)
    }

    /** Lets the provider pick the layout for its size, as it would on any launcher. */
    private fun sendSize() {
        if (width == 0 || height == 0 || appWidgetInfo == null || sent == width to height) return
        sent = width to height
        val d = resources.displayMetrics.density
        val w = width / d
        val h = height / d
        if (Build.VERSION.SDK_INT >= 31) updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
        else @Suppress("DEPRECATION") updateAppWidgetSize(null, w.toInt(), h.toInt(), w.toInt(), h.toInt())
    }

    private fun judge() {
        if (item.original) { setLayerType(LAYER_TYPE_NONE, null); return }
        val invert = clashes() != item.swap
        val m = ColorMatrix().apply { setSaturation(0f) }
        if (invert) m.postConcat(ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        setLayerType(LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
    }

    /** Draws a tiny copy to see whether the widget is light or dark. */
    private fun clashes(): Boolean {
        if (width == 0 || height == 0) return false
        val n = 40
        // Drawn by the graphics chip, because some widgets use pictures that can't be drawn any other way.
        val bmp = try {
            val copy = Picture()
            draw(copy.beginRecording(width, height))
            copy.endRecording()
            Bitmap.createBitmap(copy, n, n, Bitmap.Config.HARDWARE).copy(Bitmap.Config.ARGB_8888, false)
        } catch (_: RuntimeException) { null } ?: return false
        val px = IntArray(n * n).also { bmp.getPixels(it, 0, n, 0, 0, n, n) }
        var cover = 0f
        var light = 0f
        for (p in px) { val a = Color.alpha(p) / 255f; cover += a; light += a * Color.luminance(p or (0xFF shl 24)).let { Math.sqrt(it.toDouble()).toFloat() } }
        return shouldInvert(cover / px.size, if (cover == 0f) 0f else light / cover, Store.light)
    }
}
