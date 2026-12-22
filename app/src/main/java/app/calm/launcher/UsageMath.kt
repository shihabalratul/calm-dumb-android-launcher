package app.calm.launcher

enum class Kind { RESUMED, PAUSED, ALL_STOPPED }
data class UseEvent(val time: Long, val pkg: String, val cls: String, val kind: Kind)
data class Usage(val times: Map<String, Long>, val foreground: String?) {
    val total get() = times.values.sum()
}

/** Adds up how long each app was in front between [dayStart] and [now]. */
fun addUp(events: List<UseEvent>, dayStart: Long, now: Long): Usage {
    val times = HashMap<String, Long>()
    val openScreens = HashMap<String, MutableSet<String>>()
    val since = HashMap<String, Long>()
    val seen = HashSet<String>()
    var last: String? = null
    fun close(pkg: String, at: Long) {
        val from = since.remove(pkg) ?: return
        times[pkg] = (times[pkg] ?: 0) + (at - from).coerceAtLeast(0)
    }
    for (e in events) when (e.kind) {
        Kind.RESUMED -> {
            openScreens.getOrPut(e.pkg) { HashSet() }.add(e.cls)
            since.putIfAbsent(e.pkg, maxOf(e.time, dayStart))
            seen += e.pkg
            last = e.pkg
        }
        Kind.PAUSED -> {
            // An app already in front at midnight has no "resumed" event today.
            if (e.pkg !in seen) since[e.pkg] = dayStart
            seen += e.pkg
            val screens = openScreens[e.pkg]
            screens?.remove(e.cls)
            if (screens.isNullOrEmpty()) close(e.pkg, e.time)
        }
        Kind.ALL_STOPPED -> {
            since.keys.toList().forEach { close(it, e.time) }
            openScreens.clear()
        }
    }
    val front = last?.takeIf { it in since }
    since.keys.toList().forEach { close(it, now) }
    return Usage(times.filterValues { it > 0 }, front)
}

fun shortTime(ms: Long): String {
    val m = ms / 60_000
    return when {
        m < 60 -> "${m}m"
        m % 60 == 0L -> "${m / 60}h"
        else -> "${m / 60}h ${m % 60}m"
    }
}

/**
 * Our own note of one app's time today. Android can lose recent history in a forced restart,
 * which would otherwise hand back time that was already used.
 */
data class Seen(val day: Long, val counted: Long, val lost: Long = 0) {
    val used get() = counted + lost

    /** [now] is what Android reports at this moment. */
    fun next(today: Long, now: Long) =
        if (today != day) Seen(today, now) else Seen(day, now, lost + (counted - now).coerceAtLeast(0))

    fun encode() = "$day,$counted,$lost"

    companion object {
        fun decode(s: String?): Seen? = try {
            s?.split(",")?.let { Seen(it[0].toLong(), it[1].toLong(), it[2].toLong()) }
        } catch (_: RuntimeException) { null }
    }
}
