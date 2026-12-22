package app.calm.launcher

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

val fg get() = if (Store.light) Color.BLACK else Color.WHITE
val bg get() = if (Store.light) Color.WHITE else Color.BLACK
private fun faded(c: Int, alpha: Int) = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))

fun Context.dp(v: Number) = (v.toFloat() * resources.displayMetrics.density + 0.5f).toInt()

fun Context.label(text: CharSequence, sp: Float, color: Int = fg, light: Boolean = false) = TextView(this).apply {
    this.text = text
    textSize = sp
    setTextColor(color)
    if (light) typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
}

fun <V : View> V.tap(color: Int = fg, act: () -> Unit): V = apply {
    background = RippleDrawable(ColorStateList.valueOf(faded(color, 50)), null, ColorDrawable(Color.WHITE))
    setOnClickListener { act() }
}

fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun lp(w: Int = MATCH_PARENT, h: Int = WRAP_CONTENT, weight: Float = 0f, top: Int = 0) =
    LinearLayout.LayoutParams(w, h, weight).apply { topMargin = top }

/** A name on the left and its state on the right. */
fun Context.row(name: CharSequence, value: CharSequence, bold: Boolean = false, act: (() -> Unit)? = null): View =
    LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        val face = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        addView(label(name, 18f).apply { typeface = face }, lp(0, WRAP_CONTENT, 1f))
        addView(label(value, 14f).apply { typeface = face; gravity = Gravity.END; setPadding(dp(12), 0, 0, 0); maxWidth = dp(190) }, lp(WRAP_CONTENT))
        if (act != null) tap { act() }
    }

fun Activity.dressWindow() {
    val w = window
    w.setBackgroundDrawable(ColorDrawable(bg))
    if (Build.VERSION.SDK_INT >= 30) {
        w.setDecorFitsSystemWindows(false)
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        w.decorView.windowInsetsController?.setSystemBarsAppearance(if (Store.light) bars else 0, bars)
    } else @Suppress("DEPRECATION") {
        w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            if (Store.light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
    }
}

/** Keeps content clear of the system bars, the camera cutout and, with [keyboard], the keyboard. */
fun View.padForBars(side: Int, keyboard: Boolean = true) = setOnApplyWindowInsetsListener { v, i ->
    if (Build.VERSION.SDK_INT >= 30) {
        val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
            if (keyboard) WindowInsets.Type.ime() else 0)
        v.setPadding(side + b.left, b.top, side + b.right, b.bottom)
    } else @Suppress("DEPRECATION") {
        v.setPadding(side + i.systemWindowInsetLeft, i.systemWindowInsetTop, side + i.systemWindowInsetRight, i.systemWindowInsetBottom)
    }
    i
}

/** A plain scrolling page with a title. [fill] runs each time the page is shown. */
abstract class Page : Activity() {
    private var builtLight = false
    protected lateinit var body: LinearLayout
    protected lateinit var frame: LinearLayout
    protected lateinit var scroll: ScrollView
    abstract val heading: String

    override fun onCreate(state: Bundle?) {
        builtLight = Store.light
        if (builtLight) setTheme(R.style.CalmLight)
        super.onCreate(state)
        dressWindow()
        frame = column()
        frame.padForBars(dp(28))
        frame.addView(label(heading, 26f), lp(top = dp(20)))
        body = column()
        scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }
        frame.addView(scroll, lp(MATCH_PARENT, 0, 1f, dp(12)))
        setContentView(frame)
    }

    override fun onResume() {
        super.onResume()
        if (builtLight != Store.light) recreate() else refresh()
    }

    fun refresh() { body.removeAllViews(); fill() }
    abstract fun fill()

    protected fun note(s: String) = body.addView(label(s, 14f).apply { setLineSpacing(0f, 1.25f) }, lp(top = dp(8)))
    protected fun section(s: String) = body.addView(label(s, 14f), lp(top = dp(20)))
    protected fun line(name: CharSequence, value: CharSequence = "", bold: Boolean = false, act: (() -> Unit)? = null) =
        body.addView(row(name, value, bold, act))
}

/** Options that slide over the bottom of the screen, in the opposite colour. */
fun Activity.sheet(title: String, actions: List<Pair<String, () -> Unit>>, note: String? = null, onCancel: () -> Unit = {}): Dialog {
    val d = Dialog(this, R.style.Sheet)
    var chosen = false
    val col = column().apply { setBackgroundColor(fg); setPadding(dp(28), dp(22), dp(28), dp(20)) }
    col.addView(label(title, 15f, bg))
    if (note != null) col.addView(label(note, 15f, bg).apply { setLineSpacing(0f, 1.25f) }, lp(top = dp(8)))
    for ((name, act) in actions + ("Cancel" to onCancel)) col.addView(
        label(name, 19f, bg).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48) }.tap(bg) { chosen = true; d.dismiss(); act() }, lp())
    d.setContentView(ScrollView(this).apply { addView(col) }, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    d.window?.apply { setGravity(Gravity.BOTTOM); setLayout(MATCH_PARENT, WRAP_CONTENT) }
    d.setOnDismissListener { if (!chosen) onCancel() }
    d.show()
    return d
}
