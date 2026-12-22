package app.calm.launcher

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.HandlerThread
import android.view.accessibility.AccessibilityEvent

/**
 * Notices which app comes to the front, however it was opened, and covers it if it is locked or out of time.
 * It only receives package names. It is not allowed to read window content.
 */
class BlockService : AccessibilityService() {
    private lateinit var thread: HandlerThread
    private lateinit var work: Handler
    private val recheck = Runnable { Blocker.usage(this).foreground?.let { check(it, sure = true) } }
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { work.post(recheck) }
    }

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("block").apply { start() }
        work = Handler(thread.looper)
        registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
    }

    /** Catches an app that was opened before the service was ready, such as just after a restart or an update. */
    override fun onServiceConnected() { work.post(recheck) }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (pkg != packageName) work.post { check(pkg, sure = false) }
    }

    private fun check(pkg: String, sure: Boolean) {
        if (!Store.rulesOn || !Store.rule(pkg).isSet) return
        val usage = Blocker.usage(this)
        when (val v = Blocker.verdict(this, pkg, usage)) {
            is Verdict.Open -> if (v.leftMs != null) {
                work.removeCallbacks(recheck)
                work.postDelayed(recheck, minOf(v.leftMs + 300, 60_000L)) // at least every minute, to save the count
            }
            else -> {
                // A pop-up from this app over another one is not the app being open. Usage can lag a moment behind.
                val front = usage.foreground
                if (sure || !Blocker.canSeeUsage(this) || front == pkg) BlockActivity.show(this, pkg)
                else work.postDelayed({ if (Blocker.usage(this).foreground == pkg) check(pkg, sure = true) }, 500)
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        unregisterReceiver(unlocked)
        thread.quitSafely()
        super.onDestroy()
    }
}
