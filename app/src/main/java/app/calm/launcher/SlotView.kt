package app.calm.launcher

import android.annotation.SuppressLint
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.sign

/** True if something under ([x], [y]) can itself scroll that way. */
fun ViewGroup.scrollsAt(x: Float, y: Float, can: (View) -> Boolean): Boolean {
    for (i in childCount - 1 downTo 0) {
        val c = getChildAt(i)
        val cx = x + scrollX - c.left - c.translationX
        val cy = y + scrollY - c.top - c.translationY
        if (c.visibility != View.VISIBLE || cx < 0 || cy < 0 || cx >= c.width || cy >= c.height) continue
        if (can(c) || (c is ViewGroup && c.scrollsAt(cx, cy, can))) return true
    }
    return false
}

/**
 * One place on home holding one or more widgets. It takes over only sideways drags and long presses.
 * Every other touch goes to the widget.
 */
@SuppressLint("ViewConstructor")
class SlotView(ctx: Context, private var slot: Slot, private val views: List<View>, private val on: Events) : LinearLayout(ctx) {
    interface Events {
        fun turned(slot: Slot)
        fun options(id: Int)
        fun resized(item: Item)
        fun doneResizing()
        fun freeHeight(): Int
    }

    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val stack = FrameLayout(ctx)
    private val dots = Dots(ctx)
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var held = false
    private var sizing = false
    private var speed: VelocityTracker? = null
    private val hold = Runnable {
        held = true
        val now = android.os.SystemClock.uptimeMillis()
        MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0).let { super.dispatchTouchEvent(it); it.recycle() }
        performLongClick()
    }

    init {
        orientation = VERTICAL
        views.forEachIndexed { i, v ->
            val item = slot.items[i]
            val clock = item.id == CLOCK
            stack.addView(v, FrameLayout.LayoutParams(
                if (item.widthDp == 0) MATCH_PARENT else ctx.dp(item.widthDp),
                if (item.heightDp == 0) WRAP_CONTENT else ctx.dp(item.heightDp), Gravity.CENTER_VERTICAL or Gravity.START
            ).apply { if (clock) { marginStart = ctx.dp(14); marginEnd = ctx.dp(14) } })
        }
        addView(stack, lp())
        addView(dots, lp(MATCH_PARENT, ctx.dp(20)))
        isLongClickable = true
        setOnLongClickListener { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); on.options(slot.current.id); true }
        show()
    }

    val view get() = views[slot.at]
    val stackHeight get() = stack.height

    private fun show() {
        views.forEachIndexed { i, v -> v.visibility = if (i == slot.at) VISIBLE else INVISIBLE; v.translationX = 0f }
        dots.visibility = if (views.size > 1) VISIBLE else GONE
        dots.set(views.size, slot.at)
    }

    private fun turn(step: Int) {
        slot = slot.turned(step)
        show()
        view.translationX = step * context.dp(64).toFloat()
        view.alpha = 0f
        view.animate().translationX(0f).alpha(1f).setDuration(160).start()
        on.turned(slot)
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; held = false; dragging = false
                if (!sizing) postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (abs(e.x - downX) > slop || abs(e.y - downY) > slop) removeCallbacks(hold)
            else -> removeCallbacks(hold)
        }
        return if (held) true else super.dispatchTouchEvent(e)
    }

    override fun onDetachedFromWindow() { removeCallbacks(hold); super.onDetachedFromWindow() }

    private fun startsDrag(e: MotionEvent): Boolean {
        val dx = e.x - downX
        if (views.size < 2 || sizing || abs(dx) <= slop || abs(dx) < 1.5f * abs(e.y - downY)) return false
        if (scrollsAt(downX, downY) { it.canScrollHorizontally(if (dx < 0) 1 else -1) }) return false
        dragging = true
        speed = VelocityTracker.obtain()
        parent.requestDisallowInterceptTouchEvent(true)
        return true
    }

    override fun onInterceptTouchEvent(e: MotionEvent) = e.actionMasked == MotionEvent.ACTION_MOVE && startsDrag(e)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        speed?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (dragging || startsDrag(e)) view.translationX = e.x - downX
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                val dx = e.x - downX
                val v = speed?.run { computeCurrentVelocity(1000); xVelocity } ?: 0f
                val flung = abs(v) > context.dp(300) && sign(v) == sign(dx)
                if (e.actionMasked == MotionEvent.ACTION_UP && (abs(dx) > width / 4 || flung)) turn(if (dx < 0) 1 else -1)
                else view.animate().translationX(0f).setDuration(120).start()
                speed?.recycle(); speed = null
                dragging = false
            }
        }
        return true
    }

    /** Shows a dragging handle under the widget, limited to the sizes its provider allows. */
    @SuppressLint("ClickableViewAccessibility")
    fun startSizing(info: AppWidgetProviderInfo) {
        sizing = true
        dots.visibility = GONE
        val v = view
        v.foreground = GradientDrawable().apply { setStroke(context.dp(1), fg, context.dp(4).toFloat(), context.dp(4).toFloat()); cornerRadius = context.dp(12).toFloat() }
        val tall = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
        val wide = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
        fun least(resize: Int, normal: Int) = (if (resize in 1..normal) resize else normal).coerceAtLeast(context.dp(40))
        val minH = least(info.minResizeHeight, info.minHeight)
        val minW = least(info.minResizeWidth, info.minWidth).coerceAtMost(stack.width)
        val askedMaxH = if (Build.VERSION.SDK_INT >= 31 && info.maxResizeHeight > 0) info.maxResizeHeight else Int.MAX_VALUE
        val askedMaxW = if (Build.VERSION.SDK_INT >= 31 && info.maxResizeWidth > 0) info.maxResizeWidth else Int.MAX_VALUE
        val bar = LinearLayout(context).apply { setPadding(context.dp(14), 0, context.dp(14), 0) }
        val how = if (tall && wide) "Drag to resize" else if (tall) "Drag up or down to resize" else "Drag sideways to resize"
        val grip = context.label(how, 15f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = context.dp(48) }
        var x = 0f; var y = 0f; var w = 0; var h = 0; var maxH = 0
        grip.setOnTouchListener { g, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    g.parent.requestDisallowInterceptTouchEvent(true)
                    x = e.rawX; y = e.rawY; w = v.width; h = v.height
                    maxH = (stack.height + on.freeHeight()).coerceAtMost(askedMaxH).coerceAtLeast(h)
                }
                MotionEvent.ACTION_MOVE -> v.layoutParams = v.layoutParams.apply {
                    if (tall) height = (h + e.rawY - y).toInt().coerceIn(minOf(minH, h), maxH)
                    if (wide) width = (w + e.rawX - x).toInt().coerceIn(minOf(minW, w), maxOf(w, minOf(askedMaxW, stack.width)))
                }
                MotionEvent.ACTION_UP -> {
                    val d = resources.displayMetrics.density
                    val full = v.layoutParams.width == MATCH_PARENT || v.layoutParams.width >= stack.width - context.dp(6)
                    on.resized(slot.current.copy(
                        widthDp = if (full) 0 else (v.layoutParams.width / d).toInt(),
                        heightDp = (v.layoutParams.height / d).toInt()))
                }
            }
            true
        }
        bar.addView(grip, lp(0, WRAP_CONTENT, 1f))
        bar.addView(context.label("Done", 15f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = context.dp(48) }
            .tap { on.doneResizing() }, lp(WRAP_CONTENT))
        addView(bar, lp())
    }

    private class Dots(ctx: Context) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; strokeWidth = ctx.dp(1).toFloat() }
        private var n = 0
        private var at = 0
        fun set(n: Int, at: Int) { this.n = n; this.at = at; contentDescription = "Widget ${at + 1} of $n"; invalidate() }
        override fun onDraw(c: Canvas) {
            val gap = context.dp(16).toFloat()
            for (i in 0 until n) {
                paint.style = if (i == at) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
                c.drawCircle(width / 2f + (i - (n - 1) / 2f) * gap, height / 2f, context.dp(3).toFloat(), paint)
            }
        }
    }
}
