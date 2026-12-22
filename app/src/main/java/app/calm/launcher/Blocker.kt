package app.calm.launcher

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import android.view.accessibility.AccessibilityManager
import java.time.LocalDate
import java.time.ZoneId

/** Reads today's app use and decides whether an app may be open. */
object Blocker {
    fun canSeeUsage(ctx: Context): Boolean = @Suppress("DEPRECATION")
        (ctx.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED)

    fun canBlock(ctx: Context): Boolean = ctx.getSystemService(AccessibilityManager::class.java)
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { it.resolveInfo.serviceInfo.packageName == ctx.packageName }

    fun usage(ctx: Context): Usage {
        val now = System.currentTimeMillis()
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (!canSeeUsage(ctx)) return Usage(emptyMap(), null)
        val raw = ctx.getSystemService(UsageStatsManager::class.java).queryEvents(start, now) ?: return Usage(emptyMap(), null)
        val list = ArrayList<UseEvent>()
        val e = UsageEvents.Event()
        while (raw.getNextEvent(e)) {
            val kind = when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> Kind.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED -> Kind.PAUSED
                UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP -> Kind.ALL_STOPPED
                else -> continue
            }
            list += UseEvent(e.timeStamp, e.packageName ?: "", e.className ?: "", kind)
        }
        val u = addUp(list, start, now)
        return u.copy(times = u.times - ctx.packageName)
    }

    /** Time [pkg] was used today, including any that Android has since forgotten. */
    @Synchronized fun used(ctx: Context, pkg: String, usage: Usage? = null): Long {
        val now = (usage ?: usage(ctx)).times[pkg] ?: 0
        if (Store.rule(pkg).limitMin == 0) return now
        val seen = Store.seen(pkg)?.next(Store.today, now) ?: Seen(Store.today, now)
        Store.setSeen(pkg, seen)
        return seen.used
    }

    fun verdict(ctx: Context, pkg: String, usage: Usage? = null): Verdict {
        if (!Store.rulesOn) return Verdict.Open(null)
        val rule = Store.rule(pkg).settle(Store.today)
        if (!rule.isSet || Apps.isProtected(ctx, pkg)) return Verdict.Open(null)
        val used = if (rule.locked) 0 else used(ctx, pkg, usage)
        return rule.verdict(Store.today, used)
    }

    /** Uses up today's one extension. */
    fun grantExtra(ctx: Context, pkg: String) =
        Store.setRule(pkg, Store.rule(pkg).withExtra(Store.today, used(ctx, pkg)))
}
