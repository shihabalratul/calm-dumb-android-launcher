package app.calm.launcher

const val NO_DAY = Long.MAX_VALUE
const val EXTRA_MS = 5 * 60_000L

/**
 * What the user has set for one app. Days are LocalDate.toEpochDay().
 * Tightening a rule is immediate. Loosening one waits for the next day.
 */
data class Rule(
    val limitMin: Int = 0, // 0 = no limit
    val nextLimitMin: Int = 0,
    val nextLimitDay: Long = NO_DAY,
    val locked: Boolean = false,
    val unlockDay: Long = NO_DAY,
    val extraDay: Long = NO_DAY, // the day the one extension was used
    val extraFromMs: Long = 0, // time already used when it was granted
) {
    /** Applies changes that were waiting for [today]. */
    fun settle(today: Long): Rule {
        var r = this
        if (today >= nextLimitDay) r = r.copy(limitMin = nextLimitMin, nextLimitMin = 0, nextLimitDay = NO_DAY)
        if (today >= unlockDay) r = r.copy(locked = false, unlockDay = NO_DAY)
        return r
    }

    fun withLimit(minutes: Int, today: Long): Rule {
        val r = settle(today).copy(nextLimitMin = 0, nextLimitDay = NO_DAY)
        fun size(m: Int) = if (m == 0) Int.MAX_VALUE else m
        return if (size(minutes) > size(r.limitMin)) r.copy(nextLimitMin = minutes, nextLimitDay = today + 1)
        else r.copy(limitMin = minutes)
    }

    fun lock(today: Long) = settle(today).copy(locked = true, unlockDay = NO_DAY)
    fun unlock(today: Long) = settle(today).let { if (it.locked) it.copy(unlockDay = today + 1) else it }

    fun withExtra(today: Long, usedMs: Long): Rule =
        if (extraDay == today) this else settle(today).copy(extraDay = today, extraFromMs = usedMs)

    fun verdict(today: Long, usedMs: Long): Verdict {
        val r = settle(today)
        if (r.locked) return Verdict.Locked(endsTomorrow = r.unlockDay != NO_DAY)
        if (r.limitMin == 0) return Verdict.Open(null)
        val limitMs = r.limitMin * 60_000L
        val allowed = if (r.extraDay == today) maxOf(limitMs, r.extraFromMs + EXTRA_MS) else limitMs
        return if (usedMs < allowed) Verdict.Open(allowed - usedMs)
        else Verdict.OutOfTime(extraAvailable = r.extraDay != today, limitMin = r.limitMin)
    }

    val isSet get() = limitMin != 0 || locked

    fun encode() = listOf(limitMin, nextLimitMin, nextLimitDay, locked, unlockDay, extraDay, extraFromMs).joinToString(",")

    companion object {
        fun decode(s: String?): Rule {
            val p = s?.split(",") ?: return Rule()
            return try {
                Rule(p[0].toInt(), p[1].toInt(), p[2].toLong(), p[3].toBooleanStrict(), p[4].toLong(), p[5].toLong(), p[6].toLong())
            } catch (_: RuntimeException) { Rule() }
        }
    }
}

sealed interface Verdict {
    /** [leftMs] is null when there is no limit. */
    data class Open(val leftMs: Long?) : Verdict
    data class Locked(val endsTomorrow: Boolean) : Verdict
    data class OutOfTime(val extraAvailable: Boolean, val limitMin: Int) : Verdict
}
