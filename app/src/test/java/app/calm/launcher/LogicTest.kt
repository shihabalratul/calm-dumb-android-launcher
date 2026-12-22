package app.calm.launcher

import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    private fun on(t: Long, p: String, c: String = "A") = UseEvent(t, p, c, Kind.RESUMED)
    private fun off(t: Long, p: String, c: String = "A") = UseEvent(t, p, c, Kind.PAUSED)

    @Test fun addsUpTimeAndKnowsWhatIsInFront() {
        val u = addUp(listOf(on(10, "a"), off(30, "a"), on(30, "b"), off(40, "b"), on(50, "a")), 0, 60)
        assertEquals(mapOf("a" to 30L, "b" to 10L), u.times)
        assertEquals("a", u.foreground)
        assertEquals(40L, u.total)
    }

    @Test fun movingBetweenScreensOfOneAppIsNotCountedTwice() {
        val u = addUp(listOf(on(0, "a", "A"), on(10, "a", "B"), off(11, "a", "A"), off(20, "a", "B")), 0, 50)
        assertEquals(mapOf("a" to 20L), u.times)
        assertNull(u.foreground)
    }

    @Test fun countsFromMidnightIfAlreadyOpen() =
        assertEquals(mapOf("a" to 25L), addUp(listOf(off(125, "a"), off(130, "a")), 100, 200).times)

    @Test fun shutdownEndsEverything() {
        val u = addUp(listOf(on(0, "a"), UseEvent(5, "", "", Kind.ALL_STOPPED)), 0, 100)
        assertEquals(mapOf("a" to 5L), u.times)
        assertNull(u.foreground)
    }

    @Test fun writesTimeShortly() =
        assertEquals(listOf("0m", "59m", "1h", "2h 14m"), listOf(0L, 59, 60, 134).map { shortTime(it * 60_000) })

    private val clock = Slot(listOf(Item(CLOCK)))

    @Test fun widgetsMoveBetweenPlaces() {
        var s = listOf(clock).withOwnPlace(Item(5)).sharing(Item(6), 5)
        assertEquals(listOf(listOf(0), listOf(5, 6)), s.map { p -> p.items.map { it.id } })
        assertEquals(6, s[1].current.id)
        assertEquals(5, s[1].turned(1).current.id)
        assertEquals(5, s[1].turned(-1).current.id)
        s = s.withOwnPlace(Item(6))
        assertEquals(3, s.size)
        assertEquals(2, s.without(5).size)
        assertEquals(emptyList<Slot>(), listOf(clock).without(CLOCK))
    }

    @Test fun slotsSurviveSavingAndBadData() {
        val s = listOf(clock).withOwnPlace(Item(5, 200, 90, true, true)).sharing(Item(6), 5)
        assertEquals(s, decodeSlots(s.encode()))
        assertEquals(emptyList<Slot>(), decodeSlots(""))
        assertEquals(emptyList<Slot>(), decodeSlots("x:y"))
    }

    @Test fun cellsFollowAndroidsRule() = assertEquals(listOf(1, 2, 3, 4), listOf(40, 110, 180, 250).map { cells(it) })

    @Test fun invertsOnlyWhenItClashes() {
        assertTrue(shouldInvert(0.9f, 0.9f, lightTheme = false)) // light card on black
        assertFalse(shouldInvert(0.9f, 0.1f, lightTheme = false))
        assertTrue(shouldInvert(0.9f, 0.1f, lightTheme = true))
        assertTrue(shouldInvert(0.1f, 0.9f, lightTheme = true)) // white text on white
        assertFalse(shouldInvert(0.1f, 0.9f, lightTheme = false))
        assertFalse(shouldInvert(0.3f, 0.1f, lightTheme = false)) // a round dark widget in a wide place
        assertFalse(shouldInvert(0f, 0f, lightTheme = false))
    }

    @Test fun searchIgnoresCaseAndAccentsAndPutsPrefixFirst() {
        val apps = listOf("Email", "Maps", "Café")
        assertEquals(listOf("Maps", "Email"), search(apps, "MA") { it })
        assertEquals(listOf("Café"), search(apps, "cafe") { it })
        assertEquals(apps, search(apps, " ") { it })
    }

    @Test fun onlyNewerVersionsAreOffered() {
        assertTrue(isNewer("v0.10.0", "0.9.9")); assertTrue(isNewer("1.0", "0.9")); assertTrue(isNewer("0.1.1", "0.1"))
        for (v in listOf("0.1.0", "0.1", "0.0.9", "", "v", "1.x", "-")) assertFalse(v, isNewer(v, "0.1.0"))
    }

    @Test fun onlyNamedHttpsHostsAreAllowed() {
        val hosts = setOf("github.com")
        assertTrue(allowed("https://github.com/a/b.apk", hosts))
        for (u in listOf("http://github.com/a", "https://github.com.evil.com/a", "https://evil.com/github.com", "https://github.com@evil.com/",
            "https://me@github.com/", "https://github.com:8443/", "file:///etc/hosts", "https://sub.github.com/", "not a url", "")) assertFalse(u, allowed(u, hosts))
    }

    @Test fun forecastPageUsesPointsInEveryLanguage() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("https://www.yr.no/en/forecast/daily-table/-33.87,151.21", forecastPage(Place("Sydney", -33.8678f, 151.2073f)))
        } finally { java.util.Locale.setDefault(before) }
    }

    @Test fun temperatureUnitFollowsThePlaceAndIsAlwaysShown() {
        assertTrue(usesFahrenheit("Berlin, New Hampshire, United States"))
        for (p in listOf("Berlin, State of Berlin, Germany", "United States Square, Paris, France", "Rome", null)) assertFalse(usesFahrenheit(p))
        val w = Weather(3.3f, 0, true, 0)
        assertEquals("3°C", w.degrees(false)); assertEquals("38°F", w.degrees(true))
        assertEquals("-5°C", Weather(-5.2f, 0, true, 0).degrees(false))
    }

    @Test fun weatherCodesHaveWords() {
        assertEquals(Sky.CLEAR, sky(0)); assertEquals(Sky.PARTLY, sky(2)); assertEquals(Sky.CLOUDY, sky(3))
        assertEquals(Sky.FOG, sky(45)); assertEquals(Sky.RAIN, sky(61)); assertEquals(Sky.RAIN, sky(81))
        assertEquals(Sky.SNOW, sky(73)); assertEquals(Sky.SNOW, sky(86)); assertEquals(Sky.STORM, sky(95))
    }
}
