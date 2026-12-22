package app.calm.launcher

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

/** Reads today's app use, which Android already keeps. */
object AppUse {
    fun canSeeUsage(ctx: Context): Boolean = @Suppress("DEPRECATION")
        (ctx.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED)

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
}
