package app.calm.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.TextView

/** Shown in place of an app that is locked or out of time. */
class BlockActivity : Activity() {
    private var pkg = ""
    private lateinit var why: TextView
    private lateinit var more: TextView
    private lateinit var name: TextView
    private var readyAt = 0L
    private val tick = Runnable { countDown() }

    override fun onCreate(state: Bundle?) {
        if (Store.light) setTheme(R.style.CalmLight)
        super.onCreate(state)
        dressWindow()
        val col = column().apply { padForBars(dp(28)) }
        val middle = column().apply { gravity = Gravity.CENTER_VERTICAL }
        name = label("", 26f); why = label("", 16f).apply { setLineSpacing(0f, 1.25f) }
        more = label("", 20f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(56) }
        middle.addView(name); middle.addView(why, lp(top = dp(10))); middle.addView(more, lp(top = dp(20)))
        col.addView(middle, lp(MATCH_PARENT, 0, 1f))
        col.addView(label("Home", 16f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(56) }.tap { goHome() })
        setContentView(col)
        pkg = intent.getStringExtra(PKG) ?: ""
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); pkg = i.getStringExtra(PKG) ?: pkg }

    override fun onResume() {
        super.onResume()
        name.text = Apps.nameOf(this, pkg)
        more.visibility = TextView.GONE
        when (val v = Blocker.verdict(this, pkg)) {
            is Verdict.Open -> finish()
            is Verdict.Locked -> why.text = if (v.endsTomorrow) "Locked for the rest of today. It unlocks tomorrow." else "You locked this app."
            is Verdict.OutOfTime -> if (v.extraAvailable) {
                why.text = "Your ${shortTime(v.limitMin * 60_000L)} for today is used up."
                more.visibility = TextView.VISIBLE
                readyAt = SystemClock.elapsedRealtime() + WAIT_MS // starts again if you leave
                countDown()
            } else why.text = "You've had your 5 extra minutes. Closed until tomorrow."
        }
    }

    override fun onPause() { more.removeCallbacks(tick); super.onPause() }

    private fun countDown() {
        val left = (readyAt - SystemClock.elapsedRealtime() + 999) / 1000
        if (left > 0) {
            more.text = "5 more minutes in ${left}s"
            more.alpha = 0.6f
            more.setOnClickListener(null)
            more.isClickable = false
            more.postDelayed(tick, 250)
        } else {
            more.text = "Use it for 5 more minutes, once today"
            more.alpha = 1f
            more.tap { giveExtra() }
        }
    }

    private fun giveExtra() {
        Blocker.grantExtra(this, pkg)
        val app = packageManager.getLaunchIntentForPackage(pkg)
        if (app != null) startActivity(app) else goHome()
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = goHome()

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        private const val PKG = "pkg"
        private const val WAIT_MS = 30_000L
        fun show(ctx: Context, pkg: String) = ctx.startActivity(
            Intent(ctx, BlockActivity::class.java).putExtra(PKG, pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
}
