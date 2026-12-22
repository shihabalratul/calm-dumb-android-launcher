package app.calm.launcher

import org.junit.Assert.*
import org.junit.Test

class RuleTest {
    private val day = 100L
    private val min = 60_000L

    @Test fun noRuleIsOpen() = assertEquals(Verdict.Open(null), Rule().verdict(day, 999 * min))

    @Test fun limitCountsDownThenCloses() {
        val r = Rule().withLimit(30, day)
        assertEquals(Verdict.Open(10 * min), r.verdict(day, 20 * min))
        assertEquals(Verdict.OutOfTime(true, 30), r.verdict(day, 30 * min))
    }

    @Test fun extraFiveMinutesWorksOnceADay() {
        var r = Rule().withLimit(30, day).withExtra(day, 34 * min)
        assertEquals(Verdict.Open(5 * min), r.verdict(day, 34 * min))
        assertEquals(Verdict.OutOfTime(false, 30), r.verdict(day, 39 * min))
        r = r.withExtra(day, 39 * min)
        assertEquals(Verdict.OutOfTime(false, 30), r.verdict(day, 39 * min))
        assertEquals(Verdict.Open(30 * min), r.verdict(day + 1, 0))
        assertEquals(Verdict.OutOfTime(true, 30), r.verdict(day + 1, 31 * min))
    }

    @Test fun raisingOrRemovingALimitWaitsForTomorrow() {
        for (looser in listOf(60, 0)) {
            val r = Rule().withLimit(30, day).withLimit(looser, day)
            assertEquals(Verdict.OutOfTime(true, 30), r.verdict(day, 40 * min))
            assertTrue(r.verdict(day + 1, 40 * min) is Verdict.Open)
        }
    }

    @Test fun loweringALimitIsImmediateAndCancelsAPendingRaise() {
        val r = Rule().withLimit(30, day).withLimit(60, day).withLimit(15, day)
        assertEquals(Verdict.OutOfTime(true, 15), r.verdict(day + 1, 20 * min))
    }

    @Test fun unlockingWaitsForTomorrowAndCanBeCancelled() {
        val locked = Rule().lock(day)
        assertEquals(Verdict.Locked(false), locked.verdict(day, 0))
        val ending = locked.unlock(day)
        assertEquals(Verdict.Locked(true), ending.verdict(day, 0))
        assertEquals(Verdict.Open(null), ending.verdict(day + 1, 0))
        assertEquals(Verdict.Locked(false), ending.lock(day).verdict(day + 1, 0))
    }

    @Test fun survivesSavingAndBadData() {
        val r = Rule().withLimit(30, day).withLimit(60, day).lock(day).withExtra(day, 5)
        assertEquals(r, Rule.decode(r.encode()))
        assertEquals(Rule(), Rule.decode("nonsense"))
        assertEquals(Rule(), Rule.decode(null))
    }
}
